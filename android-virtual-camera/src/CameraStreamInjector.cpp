#include "CameraStreamInjector.h"
#include "YuvFrameConverter.h"

#include <algorithm>
#include <android/hardware_buffer.h>
#include <dlfcn.h>

namespace vcam {
namespace {

using FnANativeWindowLock = int32_t (*)(ANativeWindow*, ANativeWindow_Buffer*, ARect*);
using FnANativeWindowUnlockAndPost = int32_t (*)(ANativeWindow*);

FnANativeWindowLock g_orig_lock = nullptr;
FnANativeWindowUnlockAndPost g_orig_unlock_and_post = nullptr;

int32_t hookedANativeWindowLock(ANativeWindow* window, ANativeWindow_Buffer* out_buffer, ARect* in_out_dirty_bounds) {
    return CameraStreamInjector::instance().handleNativeWindowLock(window, out_buffer, in_out_dirty_bounds);
}

int32_t hookedANativeWindowUnlockAndPost(ANativeWindow* window) {
    return CameraStreamInjector::instance().handleNativeWindowUnlockAndPost(window);
}

}  // namespace

CameraStreamInjector& CameraStreamInjector::instance() {
    static CameraStreamInjector inst;
    return inst;
}

void CameraStreamInjector::initialize() {
    if (initialized_.exchange(true)) {
        return;
    }

    config_manager_.reloadIfChanged();
    syncDecoderWithConfig();

    g_orig_lock = reinterpret_cast<FnANativeWindowLock>(::dlsym(RTLD_NEXT, "ANativeWindow_lock"));
    g_orig_unlock_and_post =
        reinterpret_cast<FnANativeWindowUnlockAndPost>(::dlsym(RTLD_NEXT, "ANativeWindow_unlockAndPost"));

    const char* target_libs[] = {
        "libcamera2ndk.so",
        "libcameraservice.so",
        "libmediandk.so",
        "libgui.so"
    };

    for (const char* lib : target_libs) {
        hook_engine_.installGotHook(
            lib,
            "ANativeWindow_lock",
            reinterpret_cast<void*>(&hookedANativeWindowLock),
            reinterpret_cast<void**>(&g_orig_lock)
        );
        hook_engine_.installGotHook(
            lib,
            "ANativeWindow_unlockAndPost",
            reinterpret_cast<void*>(&hookedANativeWindowUnlockAndPost),
            reinterpret_cast<void**>(&g_orig_unlock_and_post)
        );
    }

    LOGI("CameraStreamInjector siap (hooks=%zu)", hook_engine_.activeHookCount());
}

void CameraStreamInjector::shutdown() {
    if (!initialized_.exchange(false)) {
        return;
    }
    hook_engine_.unhookAll();
    decoder_.stop();
    decoder_active_ = false;
    std::lock_guard<std::mutex> lock(queue_mutex_);
    frame_queue_.clear();
    has_last_frame_ = false;
    LOGI("CameraStreamInjector dimatikan.");
}

void CameraStreamInjector::syncDecoderWithConfig() {
    const Config cfg = config_manager_.getConfig();

    if (!cfg.enabled) {
        if (decoder_active_) {
            decoder_.stop();
            decoder_active_ = false;
            active_video_path_.clear();
            LOGI("Virtual camera dinonaktifkan melalui config.");
        }
        return;
    }

    if (!decoder_active_ || cfg.video_path != active_video_path_) {
        decoder_.stop();
        active_video_path_ = cfg.video_path;
        decoder_active_ = decoder_.start(
            cfg.video_path,
            cfg.loop,
            cfg.target_fps,
            [this](DecodedFrame&& frame) {
                pushDecodedFrame(std::move(frame));
            }
        );
    } else {
        decoder_.updatePlaybackOptions(cfg.loop, cfg.target_fps);
    }
}

void CameraStreamInjector::pushDecodedFrame(DecodedFrame&& frame) {
    {
        std::lock_guard<std::mutex> lock(queue_mutex_);
        if (frame_queue_.size() >= kMaxFrameQueueSize) {
            frame_queue_.pop_front();
        }
        frame_queue_.push_back(std::move(frame));
    }
    queue_cv_.notify_one();
}

bool CameraStreamInjector::popOrPeekLatestFrame(DecodedFrame& out_frame) {
    std::lock_guard<std::mutex> lock(queue_mutex_);
    if (!frame_queue_.empty()) {
        last_frame_ = std::move(frame_queue_.front());
        frame_queue_.pop_front();
        has_last_frame_ = true;
    }
    if (!has_last_frame_) {
        return false;
    }
    out_frame = last_frame_;
    return true;
}

bool CameraStreamInjector::writeLatestFrameToWindowBuffer(
    ANativeWindow_Buffer* buffer,
    const Config& config
) {
    if (!buffer || !buffer->bits || buffer->width <= 0 || buffer->height <= 0) {
        return false;
    }

    DecodedFrame src_frame;
    if (!popOrPeekLatestFrame(src_frame)) {
        return false;
    }

    if (buffer->format == AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM ||
        buffer->format == AHARDWAREBUFFER_FORMAT_R8G8B8X8_UNORM) {
        return YuvFrameConverter::convertToRgbaBuffer(
            src_frame,
            static_cast<uint8_t*>(buffer->bits),
            buffer->width,
            buffer->height,
            buffer->stride,
            config
        );
    }

    uint8_t* y_ptr = static_cast<uint8_t*>(buffer->bits);
    const int y_stride = buffer->stride > 0 ? buffer->stride : buffer->width;
    uint8_t* uv_ptr = y_ptr + static_cast<size_t>(y_stride) * static_cast<size_t>(buffer->height);

    if (config.yuv_format == PixelFormat::I420) {
        const int uv_stride = std::max(1, y_stride / 2);
        uint8_t* u_ptr = uv_ptr;
        uint8_t* v_ptr = uv_ptr + static_cast<size_t>(uv_stride) * static_cast<size_t>(buffer->height / 2);
        return YuvFrameConverter::convertToYuvBuffer(
            src_frame,
            y_ptr,
            u_ptr,
            v_ptr,
            buffer->width,
            buffer->height,
            y_stride,
            uv_stride,
            PixelFormat::I420,
            config
        );
    }

    return YuvFrameConverter::convertToYuvBuffer(
        src_frame,
        y_ptr,
        uv_ptr,
        nullptr,
        buffer->width,
        buffer->height,
        y_stride,
        y_stride,
        config.yuv_format,
        config
    );
}

int32_t CameraStreamInjector::handleNativeWindowLock(
    ANativeWindow* window,
    ANativeWindow_Buffer* out_buffer,
    ARect* in_out_dirty_bounds
) {
    if (config_manager_.reloadIfChanged()) {
        syncDecoderWithConfig();
    }

    if (!g_orig_lock) {
        return -1;
    }

    const int32_t res = g_orig_lock(window, out_buffer, in_out_dirty_bounds);
    if (res == 0 && out_buffer) {
        std::lock_guard<std::mutex> lock(active_window_mutex_);
        locked_window_ = window;
        locked_buffer_ = *out_buffer;
    }
    return res;
}

int32_t CameraStreamInjector::handleNativeWindowUnlockAndPost(ANativeWindow* window) {
    const Config cfg = config_manager_.getConfig();

    if (cfg.enabled) {
        ANativeWindow_Buffer target_buf{};
        bool has_target = false;
        {
            std::lock_guard<std::mutex> lock(active_window_mutex_);
            if (locked_window_ == window && locked_buffer_.bits != nullptr) {
                target_buf = locked_buffer_;
                has_target = true;
            }
            locked_window_ = nullptr;
            locked_buffer_ = {};
        }

        if (has_target) {
            writeLatestFrameToWindowBuffer(&target_buf, cfg);
        }
    }

    if (!g_orig_unlock_and_post) {
        return -1;
    }
    return g_orig_unlock_and_post(window);
}

}  // namespace vcam
