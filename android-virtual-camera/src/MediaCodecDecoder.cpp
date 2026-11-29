#include "MediaCodecDecoder.h"

#include <algorithm>
#include <chrono>
#include <cstring>
#include <fcntl.h>
#include <media/NdkMediaCodec.h>
#include <media/NdkMediaExtractor.h>
#include <media/NdkMediaFormat.h>
#include <sys/stat.h>
#include <unistd.h>

namespace vcam {
namespace {

constexpr int32_t kColorFormatYUV420Flexible = 0x7F420888;
constexpr int32_t kColorFormatYUV420Planar = 19;
constexpr int32_t kColorFormatYUV420SemiPlanar = 21;
constexpr int64_t kDequeueTimeoutUs = 10000;

}  // namespace

MediaCodecDecoder::~MediaCodecDecoder() {
    stop();
}

bool MediaCodecDecoder::start(
    const std::string& video_path,
    bool loop,
    int target_fps,
    FrameCallback callback
) {
    stop();

    if (video_path.empty() || !callback) {
        return false;
    }

    video_path_ = video_path;
    loop_.store(loop);
    target_fps_.store(std::max(1, target_fps));
    callback_ = std::move(callback);
    stop_requested_.store(false);
    running_.store(true);

    worker_ = std::thread(&MediaCodecDecoder::decodeLoop, this);
    return true;
}

void MediaCodecDecoder::stop() {
    stop_requested_.store(true);
    if (worker_.joinable()) {
        worker_.join();
    }
    running_.store(false);
    closePipeline();
}

void MediaCodecDecoder::updatePlaybackOptions(bool loop, int target_fps) {
    loop_.store(loop);
    target_fps_.store(std::max(1, target_fps));
}

bool MediaCodecDecoder::openPipeline() {
    std::lock_guard<std::mutex> lock(pipeline_mutex_);

    video_fd_ = ::open(video_path_.c_str(), O_RDONLY);
    if (video_fd_ < 0) {
        LOGE("Gagal membuka file MP4: %s", video_path_.c_str());
        return false;
    }

    struct stat st {};
    if (::fstat(video_fd_, &st) != 0 || st.st_size <= 0) {
        LOGE("Ukuran file MP4 tidak valid: %s", video_path_.c_str());
        ::close(video_fd_);
        video_fd_ = -1;
        return false;
    }

    extractor_ = AMediaExtractor_new();
    if (!extractor_) {
        LOGE("AMediaExtractor_new gagal");
        return false;
    }

    const media_status_t src_status =
        AMediaExtractor_setDataSourceFd(extractor_, video_fd_, 0, static_cast<off64_t>(st.st_size));
    if (src_status != AMEDIA_OK) {
        LOGE("AMediaExtractor_setDataSourceFd gagal: %d", static_cast<int>(src_status));
        return false;
    }

    const size_t track_count = AMediaExtractor_getTrackCount(extractor_);
    int selected_track = -1;
    std::string selected_mime;
    AMediaFormat* selected_format = nullptr;

    for (size_t i = 0; i < track_count; ++i) {
        AMediaFormat* fmt = AMediaExtractor_getTrackFormat(extractor_, i);
        if (!fmt) continue;
        const char* mime = nullptr;
        if (AMediaFormat_getString(fmt, AMEDIAFORMAT_KEY_MIME, &mime) && mime != nullptr) {
            if (std::strncmp(mime, "video/", 6) == 0) {
                selected_track = static_cast<int>(i);
                selected_mime = mime;
                selected_format = fmt;
                break;
            }
        }
        AMediaFormat_delete(fmt);
    }

    if (selected_track < 0 || !selected_format) {
        LOGE("Tidak ditemukan track video di %s", video_path_.c_str());
        return false;
    }

    AMediaExtractor_selectTrack(extractor_, static_cast<size_t>(selected_track));
    AMediaFormat_getInt32(selected_format, AMEDIAFORMAT_KEY_WIDTH, &width_);
    AMediaFormat_getInt32(selected_format, AMEDIAFORMAT_KEY_HEIGHT, &height_);
    AMediaFormat_setInt32(selected_format, AMEDIAFORMAT_KEY_COLOR_FORMAT, kColorFormatYUV420Flexible);

    codec_ = AMediaCodec_createDecoderByType(selected_mime.c_str());
    if (!codec_) {
        AMediaFormat_delete(selected_format);
        LOGE("Gagal membuat decoder untuk MIME: %s", selected_mime.c_str());
        return false;
    }

    const media_status_t cfg_status =
        AMediaCodec_configure(codec_, selected_format, nullptr, nullptr, 0);
    AMediaFormat_delete(selected_format);

    if (cfg_status != AMEDIA_OK) {
        LOGE("AMediaCodec_configure gagal: %d", static_cast<int>(cfg_status));
        return false;
    }

    if (AMediaCodec_start(codec_) != AMEDIA_OK) {
        LOGE("AMediaCodec_start gagal");
        return false;
    }

    stride_ = width_;
    slice_height_ = height_;
    crop_left_ = 0;
    crop_top_ = 0;
    crop_right_ = std::max(0, width_ - 1);
    crop_bottom_ = std::max(0, height_ - 1);
    color_format_ = kColorFormatYUV420SemiPlanar;

    LOGI("Decoder MP4 aktif: %s (%s %dx%d)", video_path_.c_str(), selected_mime.c_str(), width_, height_);
    return true;
}

void MediaCodecDecoder::closePipeline() {
    std::lock_guard<std::mutex> lock(pipeline_mutex_);
    if (codec_) {
        AMediaCodec_stop(codec_);
        AMediaCodec_delete(codec_);
        codec_ = nullptr;
    }
    if (extractor_) {
        AMediaExtractor_delete(extractor_);
        extractor_ = nullptr;
    }
    if (video_fd_ >= 0) {
        ::close(video_fd_);
        video_fd_ = -1;
    }
}

void MediaCodecDecoder::decodeLoop() {
    if (!openPipeline()) {
        running_.store(false);
        closePipeline();
        return;
    }

    bool saw_input_eos = false;
    auto playback_start_wall = std::chrono::steady_clock::now();
    int64_t first_pts_us = -1;

    while (!stop_requested_.load()) {
        if (!saw_input_eos) {
            const ssize_t in_idx = AMediaCodec_dequeueInputBuffer(codec_, kDequeueTimeoutUs);
            if (in_idx >= 0) {
                size_t buf_size = 0;
                uint8_t* in_buf = AMediaCodec_getInputBuffer(codec_, static_cast<size_t>(in_idx), &buf_size);
                const ssize_t sample_size = in_buf ? AMediaExtractor_readSampleData(extractor_, in_buf, buf_size) : -1;

                if (sample_size < 0) {
                    AMediaCodec_queueInputBuffer(
                        codec_, static_cast<size_t>(in_idx), 0, 0, 0, AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM);
                    saw_input_eos = true;
                } else {
                    const int64_t pts_us = AMediaExtractor_getSampleTime(extractor_);
                    AMediaCodec_queueInputBuffer(
                        codec_, static_cast<size_t>(in_idx), 0, static_cast<size_t>(sample_size),
                        static_cast<uint64_t>(std::max<int64_t>(0, pts_us)), 0);
                    AMediaExtractor_advance(extractor_);
                }
            }
        }

        AMediaCodecBufferInfo info {};
        const ssize_t out_idx = AMediaCodec_dequeueOutputBuffer(codec_, &info, kDequeueTimeoutUs);

        if (out_idx == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED) {
            AMediaFormat* out_fmt = AMediaCodec_getOutputFormat(codec_);
            if (out_fmt) {
                AMediaFormat_getInt32(out_fmt, AMEDIAFORMAT_KEY_WIDTH, &width_);
                AMediaFormat_getInt32(out_fmt, AMEDIAFORMAT_KEY_HEIGHT, &height_);
                if (!AMediaFormat_getInt32(out_fmt, AMEDIAFORMAT_KEY_STRIDE, &stride_)) {
                    stride_ = width_;
                }
                if (!AMediaFormat_getInt32(out_fmt, "slice-height", &slice_height_)) {
                    slice_height_ = height_;
                }
                if (!AMediaFormat_getInt32(out_fmt, "crop-left", &crop_left_)) crop_left_ = 0;
                if (!AMediaFormat_getInt32(out_fmt, "crop-top", &crop_top_)) crop_top_ = 0;
                if (!AMediaFormat_getInt32(out_fmt, "crop-right", &crop_right_)) {
                    crop_right_ = std::max(0, width_ - 1);
                }
                if (!AMediaFormat_getInt32(out_fmt, "crop-bottom", &crop_bottom_)) {
                    crop_bottom_ = std::max(0, height_ - 1);
                }
                AMediaFormat_getInt32(out_fmt, AMEDIAFORMAT_KEY_COLOR_FORMAT, &color_format_);
                AMediaFormat_delete(out_fmt);
                LOGI("Format output decoder: %dx%d stride=%d slice=%d crop=[%d,%d,%d,%d] color=0x%x",
                     width_, height_, stride_, slice_height_,
                     crop_left_, crop_top_, crop_right_, crop_bottom_, color_format_);
            }
            continue;
        }

        if (out_idx < 0) {
            continue;
        }

        if (info.size > 0 && width_ > 0 && height_ > 0) {
            size_t out_buf_size = 0;
            const uint8_t* out_buf = AMediaCodec_getOutputBuffer(codec_, static_cast<size_t>(out_idx), &out_buf_size);

            if (out_buf && info.offset + info.size <= out_buf_size) {
                const uint8_t* raw = out_buf + info.offset;
                const int eff_stride = std::max(width_, stride_);
                const int eff_slice = std::max(height_, slice_height_);

                DecodedFrame frame;
                frame.width = width_;
                frame.height = height_;
                frame.stride = eff_stride;
                frame.slice_height = eff_slice;
                frame.crop_left = crop_left_;
                frame.crop_top = crop_top_;
                frame.crop_right = crop_right_;
                frame.crop_bottom = crop_bottom_;
                frame.timestamp_us = info.presentationTimeUs;
                frame.pixel_format = (color_format_ == kColorFormatYUV420Planar)
                                         ? PixelFormat::I420
                                         : PixelFormat::NV12;
                frame.data.assign(raw, raw + info.size);

                // Pacing berdasarkan PTS video dan target_fps
                if (first_pts_us < 0) {
                    first_pts_us = info.presentationTimeUs;
                    playback_start_wall = std::chrono::steady_clock::now();
                } else {
                    const int64_t pts_delta_us = std::max<int64_t>(0, info.presentationTimeUs - first_pts_us);
                    const int fps = std::max(1, target_fps_.load());
                    const int64_t min_interval_us = 1000000LL / fps;
                    const auto target_wall =
                        playback_start_wall + std::chrono::microseconds(std::max(pts_delta_us, min_interval_us));
                    const auto now = std::chrono::steady_clock::now();
                    if (target_wall > now) {
                        std::this_thread::sleep_for(target_wall - now);
                    }
                }

                if (callback_) {
                    callback_(std::move(frame));
                }
            }
        }

        AMediaCodec_releaseOutputBuffer(codec_, static_cast<size_t>(out_idx), false);

        if (info.flags & AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) {
            if (loop_.load()) {
                AMediaCodec_flush(codec_);
                AMediaExtractor_seekTo(extractor_, 0, AMEDIAEXTRACTOR_SEEK_PREVIOUS_SYNC);
                saw_input_eos = false;
                first_pts_us = -1;
                LOGD("EOS tercapai -> looping ke awal video.");
            } else {
                break;
            }
        }
    }

    running_.store(false);
    closePipeline();
}

}  // namespace vcam
