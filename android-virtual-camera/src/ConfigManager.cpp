#include "ConfigManager.h"

#include <algorithm>
#include <cctype>
#include <fstream>
#include <sstream>
#include <sys/stat.h>

namespace vcam {
namespace {

std::string trim(const std::string& s) {
    size_t start = 0;
    while (start < s.size() && std::isspace(static_cast<unsigned char>(s[start]))) {
        ++start;
    }
    size_t end = s.size();
    while (end > start && std::isspace(static_cast<unsigned char>(s[end - 1]))) {
        --end;
    }
    return s.substr(start, end - start);
}

std::string toLower(std::string s) {
    std::transform(s.begin(), s.end(), s.begin(), [](unsigned char c) {
        return static_cast<char>(std::tolower(c));
    });
    return s;
}

bool extractRawValue(const std::string& json, const std::string& key, std::string& out_val) {
    const std::string pattern = "\"" + key + "\"";
    size_t key_pos = json.find(pattern);
    if (key_pos == std::string::npos) {
        return false;
    }
    size_t colon_pos = json.find(':', key_pos + pattern.size());
    if (colon_pos == std::string::npos) {
        return false;
    }
    size_t val_start = colon_pos + 1;
    while (val_start < json.size() && std::isspace(static_cast<unsigned char>(json[val_start]))) {
        ++val_start;
    }
    if (val_start >= json.size()) {
        return false;
    }

    if (json[val_start] == '"') {
        size_t val_end = val_start + 1;
        while (val_end < json.size()) {
            if (json[val_end] == '"' && json[val_end - 1] != '\\') {
                break;
            }
            ++val_end;
        }
        if (val_end >= json.size()) {
            return false;
        }
        out_val = json.substr(val_start + 1, val_end - val_start - 1);
        return true;
    }

    size_t val_end = val_start;
    while (val_end < json.size() && json[val_end] != ',' && json[val_end] != '}' &&
           !std::isspace(static_cast<unsigned char>(json[val_end]))) {
        ++val_end;
    }
    out_val = trim(json.substr(val_start, val_end - val_start));
    return !out_val.empty();
}

bool parseBool(const std::string& val, bool fallback) {
    const std::string lower = toLower(val);
    if (lower == "true" || lower == "1") return true;
    if (lower == "false" || lower == "0") return false;
    return fallback;
}

int parseInt(const std::string& val, int fallback) {
    try {
        return std::stoi(val);
    } catch (...) {
        return fallback;
    }
}

}  // namespace

std::string ConfigManager::resolveConfigPath() const {
    struct stat st {};
    if (::stat(kOverrideConfigPath, &st) == 0 && S_ISREG(st.st_mode)) {
        return kOverrideConfigPath;
    }
    if (::stat(kSystemConfigPath, &st) == 0 && S_ISREG(st.st_mode)) {
        return kSystemConfigPath;
    }
    return kOverrideConfigPath;
}

bool ConfigManager::reloadIfChanged() {
    const auto now = std::chrono::steady_clock::now();
    {
        std::lock_guard<std::mutex> lock(mutex_);
        if (last_check_time_.time_since_epoch().count() != 0 &&
            std::chrono::duration_cast<std::chrono::milliseconds>(now - last_check_time_).count() < 500) {
            return false;
        }
    }

    const std::string path = resolveConfigPath();
    struct stat st {};
    if (::stat(path.c_str(), &st) != 0) {
        std::lock_guard<std::mutex> lock(mutex_);
        last_check_time_ = now;
        return false;
    }

    {
        std::lock_guard<std::mutex> lock(mutex_);
        last_check_time_ = now;
        if (path == last_path_ &&
            static_cast<int64_t>(st.st_mtime) == last_mtime_sec_ &&
            static_cast<int64_t>(st.st_size) == last_size_bytes_) {
            return false;
        }
    }

    std::ifstream ifs(path);
    if (!ifs.is_open()) {
        LOGW("Gagal membuka file konfigurasi: %s", path.c_str());
        return false;
    }

    std::ostringstream oss;
    oss << ifs.rdbuf();
    Config parsed;
    if (!parseJson(oss.str(), parsed)) {
        LOGW("Format JSON konfigurasi tidak valid: %s", path.c_str());
        return false;
    }

    std::lock_guard<std::mutex> lock(mutex_);
    const bool changed = (parsed != config_);
    config_ = parsed;
    last_path_ = path;
    last_mtime_sec_ = static_cast<int64_t>(st.st_mtime);
    last_size_bytes_ = static_cast<int64_t>(st.st_size);
    g_verbose_logs = config_.log_verbose;

    if (changed) {
        LOGI("Konfigurasi dimuat (%s): enabled=%d, video=%s, loop=%d, mirror=%d, flip=%d, rot=%d, fps=%d",
             path.c_str(),
             config_.enabled ? 1 : 0,
             config_.video_path.c_str(),
             config_.loop ? 1 : 0,
             config_.mirror ? 1 : 0,
             config_.flip_vertical ? 1 : 0,
             config_.rotation_deg,
             config_.target_fps);
    }
    return changed;
}

Config ConfigManager::getConfig() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return config_;
}

std::string ConfigManager::activeConfigPath() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return last_path_.empty() ? resolveConfigPath() : last_path_;
}

bool ConfigManager::parseJson(const std::string& json_text, Config& out_config) {
    if (json_text.find('{') == std::string::npos || json_text.find('}') == std::string::npos) {
        return false;
    }

    Config cfg;
    std::string val;

    if (extractRawValue(json_text, "enabled", val)) {
        cfg.enabled = parseBool(val, cfg.enabled);
    }
    if (extractRawValue(json_text, "video_path", val) && !val.empty()) {
        cfg.video_path = val;
    }
    if (extractRawValue(json_text, "loop", val)) {
        cfg.loop = parseBool(val, cfg.loop);
    }
    if (extractRawValue(json_text, "mirror", val)) {
        cfg.mirror = parseBool(val, cfg.mirror);
    } else if (extractRawValue(json_text, "mirror_horizontal", val)) {
        cfg.mirror = parseBool(val, cfg.mirror);
    }
    if (extractRawValue(json_text, "flip_vertical", val)) {
        cfg.flip_vertical = parseBool(val, cfg.flip_vertical);
    }
    if (extractRawValue(json_text, "rotation_deg", val)) {
        int rot = parseInt(val, 0) % 360;
        if (rot < 0) rot += 360;
        if (rot == 90 || rot == 180 || rot == 270) {
            cfg.rotation_deg = rot;
        } else {
            cfg.rotation_deg = 0;
        }
    }
    if (extractRawValue(json_text, "scale_mode", val)) {
        const std::string lower = toLower(val);
        if (lower == "fit") cfg.scale_mode = ScaleMode::FIT;
        else if (lower == "stretch") cfg.scale_mode = ScaleMode::STRETCH;
        else cfg.scale_mode = ScaleMode::CROP;
    }
    if (extractRawValue(json_text, "target_fps", val)) {
        cfg.target_fps = std::max(1, std::min(120, parseInt(val, 30)));
    }
    if (extractRawValue(json_text, "target_width", val)) {
        cfg.target_width = std::max(64, std::min(4096, parseInt(val, 1280)));
    }
    if (extractRawValue(json_text, "target_height", val)) {
        cfg.target_height = std::max(64, std::min(4096, parseInt(val, 720)));
    }
    if (extractRawValue(json_text, "yuv_format", val)) {
        const std::string lower = toLower(val);
        if (lower == "nv12") cfg.yuv_format = PixelFormat::NV12;
        else if (lower == "i420" || lower == "yuv420") cfg.yuv_format = PixelFormat::I420;
        else cfg.yuv_format = PixelFormat::NV21;
    }
    if (extractRawValue(json_text, "log_verbose", val)) {
        cfg.log_verbose = parseBool(val, cfg.log_verbose);
    }

    out_config = cfg;
    return true;
}

}  // namespace vcam
