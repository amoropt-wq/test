#pragma once

#include <android/log.h>
#include <cstdint>
#include <string>
#include <vector>

#define VCAM_TAG "VirtualCam"

#define LOGI(fmt, ...) __android_log_print(ANDROID_LOG_INFO, VCAM_TAG, fmt, ##__VA_ARGS__)
#define LOGW(fmt, ...) __android_log_print(ANDROID_LOG_WARN, VCAM_TAG, fmt, ##__VA_ARGS__)
#define LOGE(fmt, ...) __android_log_print(ANDROID_LOG_ERROR, VCAM_TAG, fmt, ##__VA_ARGS__)
#define LOGD(fmt, ...)                                                                             \
    do {                                                                                           \
        if (vcam::g_verbose_logs) {                                                                \
            __android_log_print(ANDROID_LOG_DEBUG, VCAM_TAG, fmt, ##__VA_ARGS__);                  \
        }                                                                                          \
    } while (0)

namespace vcam {

inline bool g_verbose_logs = false;

constexpr const char* kOverrideConfigPath = "/data/local/tmp/virtual_cam_config.json";
constexpr const char* kSystemConfigPath = "/system/etc/virtual_cam_config.json";
constexpr const char* kDefaultVideoPath = "/data/local/tmp/virtual_cam.mp4";
constexpr size_t kMaxFrameQueueSize = 4;

enum class PixelFormat {
    I420,
    NV12,
    NV21,
    RGBA8888
};

enum class ScaleMode {
    FIT,
    CROP,
    STRETCH
};

struct Config {
    bool enabled = true;
    std::string video_path = kDefaultVideoPath;
    bool loop = true;
    bool mirror = false;
    bool flip_vertical = false;
    int rotation_deg = 0;
    ScaleMode scale_mode = ScaleMode::CROP;
    int target_fps = 30;
    int target_width = 1280;
    int target_height = 720;
    PixelFormat yuv_format = PixelFormat::NV21;
    bool log_verbose = false;

    bool operator==(const Config& other) const {
        return enabled == other.enabled &&
               video_path == other.video_path &&
               loop == other.loop &&
               mirror == other.mirror &&
               flip_vertical == other.flip_vertical &&
               rotation_deg == other.rotation_deg &&
               scale_mode == other.scale_mode &&
               target_fps == other.target_fps &&
               target_width == other.target_width &&
               target_height == other.target_height &&
               yuv_format == other.yuv_format &&
               log_verbose == other.log_verbose;
    }

    bool operator!=(const Config& other) const {
        return !(*this == other);
    }
};

struct DecodedFrame {
    std::vector<uint8_t> data;
    int width = 0;
    int height = 0;
    int stride = 0;
    int slice_height = 0;
    int crop_left = 0;
    int crop_top = 0;
    int crop_right = 0;
    int crop_bottom = 0;
    PixelFormat pixel_format = PixelFormat::NV12;
    int64_t timestamp_us = 0;
};

}  // namespace vcam
