#include "HookEngine.h"
#include "Common.h"

#include <cstdint>
#include <cstring>
#include <elf.h>
#include <fstream>
#include <sstream>
#include <sys/mman.h>
#include <unistd.h>

namespace vcam {
namespace {

#if defined(__LP64__)
using ElfEhdr = Elf64_Ehdr;
using ElfPhdr = Elf64_Phdr;
using ElfDyn = Elf64_Dyn;
using ElfSym = Elf64_Sym;
using ElfRela = Elf64_Rela;
using ElfRel = Elf64_Rel;
#define ELF_R_SYM(val) ELF64_R_SYM(val)
#else
using ElfEhdr = Elf32_Ehdr;
using ElfPhdr = Elf32_Phdr;
using ElfDyn = Elf32_Dyn;
using ElfSym = Elf32_Sym;
using ElfRela = Elf32_Rela;
using ElfRel = Elf32_Rel;
#define ELF_R_SYM(val) ELF32_R_SYM(val)
#endif

struct MappedModule {
    uintptr_t base_addr = 0;
    std::string path;
};

std::vector<MappedModule> findMappedModules(const std::string& substr) {
    std::vector<MappedModule> result;
    std::ifstream maps("/proc/self/maps");
    std::string line;

    while (std::getline(maps, line)) {
        if (line.find(substr) == std::string::npos) {
            continue;
        }
        std::istringstream iss(line);
        std::string addr_range;
        std::string perms;
        std::string offset;
        std::string dev;
        std::string inode;
        std::string path;
        if (!(iss >> addr_range >> perms >> offset >> dev >> inode)) {
            continue;
        }
        std::getline(iss, path);
        const size_t dash = addr_range.find('-');
        if (dash == std::string::npos || offset != "00000000") {
            continue;
        }

        const uintptr_t base = static_cast<uintptr_t>(std::stoull(addr_range.substr(0, dash), nullptr, 16));
        bool duplicate = false;
        for (const auto& m : result) {
            if (m.base_addr == base) {
                duplicate = true;
                break;
            }
        }
        if (!duplicate) {
            result.push_back({base, path});
        }
    }
    return result;
}

bool makeSlotWritable(void* slot_addr, bool writable) {
    const uintptr_t page_size = static_cast<uintptr_t>(::sysconf(_SC_PAGESIZE));
    const uintptr_t page_start = reinterpret_cast<uintptr_t>(slot_addr) & ~(page_size - 1);
    const int prot = writable ? (PROT_READ | PROT_WRITE) : PROT_READ;
    return ::mprotect(reinterpret_cast<void*>(page_start), page_size, prot) == 0;
}

void** findGotSlotForSymbol(uintptr_t base_addr, const std::string& symbol_name) {
    const auto* ehdr = reinterpret_cast<const ElfEhdr*>(base_addr);
    if (std::memcmp(ehdr->e_ident, ELFMAG, SELFMAG) != 0) {
        return nullptr;
    }

    const auto* phdrs = reinterpret_cast<const ElfPhdr*>(base_addr + ehdr->e_phoff);
    uintptr_t load_bias = 0;
    const ElfDyn* dynamic_section = nullptr;

    bool found_first_load = false;
    for (uint16_t i = 0; i < ehdr->e_phnum; ++i) {
        if (phdrs[i].p_type == PT_LOAD && !found_first_load) {
            load_bias = base_addr - phdrs[i].p_vaddr;
            found_first_load = true;
        } else if (phdrs[i].p_type == PT_DYNAMIC) {
            dynamic_section = reinterpret_cast<const ElfDyn*>(load_bias + phdrs[i].p_vaddr);
        }
    }

    if (!dynamic_section) {
        return nullptr;
    }

    uintptr_t jmprel = 0;
    size_t pltrelsz = 0;
    int pltrel_type = DT_RELA;
    const ElfSym* symtab = nullptr;
    const char* strtab = nullptr;

    for (const ElfDyn* dyn = dynamic_section; dyn->d_tag != DT_NULL; ++dyn) {
        switch (dyn->d_tag) {
            case DT_JMPREL:
                jmprel = load_bias + dyn->d_un.d_ptr;
                break;
            case DT_PLTRELSZ:
                pltrelsz = dyn->d_un.d_val;
                break;
            case DT_PLTREL:
                pltrel_type = static_cast<int>(dyn->d_un.d_val);
                break;
            case DT_SYMTAB:
                symtab = reinterpret_cast<const ElfSym*>(load_bias + dyn->d_un.d_ptr);
                break;
            case DT_STRTAB:
                strtab = reinterpret_cast<const char*>(load_bias + dyn->d_un.d_ptr);
                break;
            default:
                break;
        }
    }

    if (!jmprel || !pltrelsz || !symtab || !strtab) {
        return nullptr;
    }

    if (pltrel_type == DT_RELA) {
        const size_t count = pltrelsz / sizeof(ElfRela);
        const auto* relas = reinterpret_cast<const ElfRela*>(jmprel);
        for (size_t i = 0; i < count; ++i) {
            const uint32_t sym_idx = ELF_R_SYM(relas[i].r_info);
            const char* name = strtab + symtab[sym_idx].st_name;
            if (symbol_name == name) {
                return reinterpret_cast<void**>(load_bias + relas[i].r_offset);
            }
        }
    } else {
        const size_t count = pltrelsz / sizeof(ElfRel);
        const auto* rels = reinterpret_cast<const ElfRel*>(jmprel);
        for (size_t i = 0; i < count; ++i) {
            const uint32_t sym_idx = ELF_R_SYM(rels[i].r_info);
            const char* name = strtab + symtab[sym_idx].st_name;
            if (symbol_name == name) {
                return reinterpret_cast<void**>(load_bias + rels[i].r_offset);
            }
        }
    }

    return nullptr;
}

}  // namespace

HookEngine::~HookEngine() {
    unhookAll();
}

bool HookEngine::installGotHook(
    const std::string& library_substring,
    const std::string& symbol_name,
    void* replacement_fn,
    void** out_original_fn
) {
    if (library_substring.empty() || symbol_name.empty() || !replacement_fn) {
        return false;
    }

    const auto modules = findMappedModules(library_substring);
    if (modules.empty()) {
        LOGD("Library target tidak ditemukan di maps: %s", library_substring.c_str());
        return false;
    }

    std::lock_guard<std::mutex> lock(mutex_);
    bool hooked_any = false;

    for (const auto& mod : modules) {
        void** got_slot = findGotSlotForSymbol(mod.base_addr, symbol_name);
        if (!got_slot) {
            continue;
        }

        void* orig = *got_slot;
        if (orig == replacement_fn) {
            continue;
        }

        if (!makeSlotWritable(got_slot, true)) {
            LOGW("mprotect writable gagal untuk simbol %s di %s", symbol_name.c_str(), mod.path.c_str());
            continue;
        }

        *got_slot = replacement_fn;
        __builtin___clear_cache(reinterpret_cast<char*>(got_slot), reinterpret_cast<char*>(got_slot + 1));

        if (out_original_fn && *out_original_fn == nullptr) {
            *out_original_fn = orig;
        }

        hooks_.push_back(HookRecord{
            library_substring,
            symbol_name,
            got_slot,
            orig,
            replacement_fn
        });

        LOGI("Hook terpasang: %s -> %s (slot=%p)", mod.path.c_str(), symbol_name.c_str(), static_cast<void*>(got_slot));
        hooked_any = true;
    }

    return hooked_any;
}

void HookEngine::unhookAll() {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto it = hooks_.rbegin(); it != hooks_.rend(); ++it) {
        if (it->got_slot && it->original_fn) {
            if (makeSlotWritable(it->got_slot, true)) {
                *(it->got_slot) = it->original_fn;
                __builtin___clear_cache(reinterpret_cast<char*>(it->got_slot),
                                        reinterpret_cast<char*>(it->got_slot + 1));
            }
        }
    }
    hooks_.clear();
    LOGI("Semua hook telah dilepas.");
}

size_t HookEngine::activeHookCount() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return hooks_.size();
}

}  // namespace vcam
