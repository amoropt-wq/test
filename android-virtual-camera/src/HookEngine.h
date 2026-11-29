#pragma once

#include <mutex>
#include <string>
#include <vector>

namespace vcam {

struct HookRecord {
    std::string library_substring;
    std::string symbol_name;
    void** got_slot = nullptr;
    void* original_fn = nullptr;
    void* replacement_fn = nullptr;
};

class HookEngine {
public:
    HookEngine() = default;
    ~HookEngine();

    HookEngine(const HookEngine&) = delete;
    HookEngine& operator=(const HookEngine&) = delete;

    // Memasang PLT/GOT hook pada library yang cocok di memori proses (/proc/self/maps).
    bool installGotHook(
        const std::string& library_substring,
        const std::string& symbol_name,
        void* replacement_fn,
        void** out_original_fn
    );

    void unhookAll();
    size_t activeHookCount() const;

private:
    mutable std::mutex mutex_;
    std::vector<HookRecord> hooks_;
};

}  // namespace vcam
