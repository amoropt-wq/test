#pragma once

#include "Common.h"
#include <atomic>
#include <functional>
#include <mutex>
#include <string>
#include <thread>

struct AMediaExtractor;
struct AMediaCodec;

namespace vcam {

class MediaCodecDecoder {
public:
    using FrameCallback = std::function<void(DecodedFrame&&)>;

    MediaCodecDecoder() = default;
    ~MediaCodecDecoder();

    MediaCodecDecoder(const MediaCodecDecoder&) = delete;
    MediaCodecDecoder& operator=(const MediaCodecDecoder&) = delete;

    bool start(const std::string& video_path, bool loop, int target_fps, FrameCallback callback);
    void stop();
    void updatePlaybackOptions(bool loop, int target_fps);
    bool isRunning() const { return running_.load(); }

private:
    void decodeLoop();
    bool openPipeline();
    void closePipeline();

    std::string video_path_;
    std::atomic<bool> loop_{true};
    std::atomic<int> target_fps_{30};
    std::atomic<bool> running_{false};
    std::atomic<bool> stop_requested_{false};

    FrameCallback callback_;
    std::thread worker_;
    std::mutex pipeline_mutex_;

    AMediaExtractor* extractor_ = nullptr;
    AMediaCodec* codec_ = nullptr;
    int video_fd_ = -1;
    int32_t width_ = 0;
    int32_t height_ = 0;
    int32_t stride_ = 0;
    int32_t slice_height_ = 0;
    int32_t crop_left_ = 0;
    int32_t crop_top_ = 0;
    int32_t crop_right_ = 0;
    int32_t crop_bottom_ = 0;
    int32_t color_format_ = 0;
};

}  // namespace vcam
