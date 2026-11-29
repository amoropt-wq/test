#pragma once

#include "Common.h"
#include "ConfigManager.h"
#include "HookEngine.h"
#include "MediaCodecDecoder.h"

#include <android/native_window.h>
#include <atomic>
#include <condition_variable>
#include <deque>
#include <mutex>

namespace vcam {

class CameraStreamInjector {
public:
    static CameraStreamInjector& instance();

    void initialize();
    void shutdown();

    void pushDecodedFrame(DecodedFrame&& frame);
    bool writeLatestFrameToWindowBuffer(ANativeWindow_Buffer* buffer, const Config& config);

    int32_t handleNativeWindowLock(ANativeWindow* window, ANativeWindow_Buffer* out_buffer, ARect* in_out_dirty_bounds);
    int32_t handleNativeWindowUnlockAndPost(ANativeWindow* window);

private:
    CameraStreamInjector() = default;
    ~CameraStreamInjector() = default;

    void syncDecoderWithConfig();
    bool popOrPeekLatestFrame(DecodedFrame& out_frame);

    ConfigManager config_manager_;
    MediaCodecDecoder decoder_;
    HookEngine hook_engine_;

    std::mutex queue_mutex_;
    std::condition_variable queue_cv_;
    std::deque<DecodedFrame> frame_queue_;
    DecodedFrame last_frame_;
    bool has_last_frame_ = false;

    std::mutex active_window_mutex_;
    ANativeWindow* locked_window_ = nullptr;
    ANativeWindow_Buffer locked_buffer_{};

    std::atomic<bool> initialized_{false};
    std::string active_video_path_;
    bool decoder_active_ = false;
};

}  // namespace vcam
