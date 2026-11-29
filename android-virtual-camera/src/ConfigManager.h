#pragma once

#include "Common.h"
#include <chrono>
#include <mutex>
#include <string>

namespace vcam {

class ConfigManager {
public:
    ConfigManager() = default;

    bool reloadIfChanged();
    Config getConfig() const;
    std::string activeConfigPath() const;

    static bool parseJson(const std::string& json_text, Config& out_config);

private:
    std::string resolveConfigPath() const;

    mutable std::mutex mutex_;
    Config config_;
    std::string last_path_;
    int64_t last_mtime_sec_ = -1;
    int64_t last_size_bytes_ = -1;
    std::chrono::steady_clock::time_point last_check_time_{};
};

}  // namespace vcam
