// Desktop long-press share: native patch for the HyperOS 4 launcher (com.miui.home).
//
// The Android 17 launcher is a Flutter Dart AOT application (libapp.so) with no
// ART runtime, so Java hooks never load in it.  The launcher's top action row
// (edit / info / delete ...) is built from the system shortcut entries, and the
// "share app" entry is gated in ValidShareAppShortcutMenu:
//
//   1) isValid is a stub that always returns false (reference build 0x1b8adcc):
//         add x0, x22, #0x30   ; false  (x22 = null singleton)
//         b   #0x1970f3c       ; AsyncResult(false)
//      Only the final return word is patched to `add x0, x22, #0x20` (true),
//      leaving the class/context type checks at the entry untouched.
//   2) onItemClick (0x18a1e2c) early-returns through three static gates:
//      * 0x18a1ef0  tbnz w0,#4 -> 0x18a1f04   (drag-state gate)
//          patched to `b 0x18a1f04` so the guard falls straight through.
//      * 0x18a1f28  b.eq 0x18a1f6c            (existsSync == null gate)
//      * 0x18a1f2c  tbnz w0,#4 -> 0x18a1f6c   (existsSync == false gate)
//          both patched to NOP so the click continues into the disclaimer /
//          share flow.
//
// Each site is located by scanning the executable segment for a unique
// instruction fingerprint (so minor launcher version shifts still work);
// anything other than exactly one match fails closed.  The patches live in
// private COW pages and are healed by a small watchdog if HyperOS memory
// cleanup drops the pages.

#include <android/log.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <link.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>

#define TAG "HomeShareNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

constexpr char kLauncherProcess[] = "com.miui.home";
constexpr uintptr_t kPageSize = 4096;
constexpr uint32_t kNop = 0xd503201fu;

constexpr int kFingerprintWords = 5;
constexpr int kMaxSites = 3;
constexpr int kMaxPatchesPerSite = 2;

struct PatchWord {
    int index;           // word index inside the fingerprint window
    uint32_t original;   // instruction word in the stock launcher
    uint32_t patched;    // instruction word after patching
};

struct PatchSite {
    const char* name;
    uint32_t fp[kFingerprintWords];
    int patch_count;
    PatchWord patches[kMaxPatchesPerSite];
    uintptr_t resolved_fp;  // runtime address of fp[0], 0 = not installed
};

// Site 0: ValidShareAppShortcutMenu.isValid final return (0x1b8adc0..):
//   f9449c42  ldr  x2, [x2, #0x938]
//   f9409364  ldr  x4, [x27, #0x120]
//   97b5d17f  bl   #0x8ff3c4
//   9100c2c0  add  x0, x22, #0x30   ; false  -> 910082c0 = add x0, x22, #0x20
//   17f7985b  b    #0x1970f3c
//
// Site 1: ValidShareAppShortcutMenu.onItemClick drag-state gate (0x18a1ee4..):
//   b840b001  ldur w1, [x0, #0xb]
//   8b1c8021  add  x1, x1, x28, lsl #32
//   97ffaf65  bl   #0x188dc80
//   372000a0  tbnz w0, #4, #0x18a1f04  -> 14000005 = b #0x18a1f04
//   aa1603e0  mov  x0, x22
//
// Site 2: ValidShareAppShortcutMenu.onItemClick existsSync gate (0x18a1f24..):
//   6b16001f  cmp  w0, w22
//   54000220  b.eq #0x18a1f6c   -> nop
//   37200200  tbnz w0, #4, #0x18a1f6c -> nop
//   9141f761  add  x1, x27, #0x7d, lsl #12
//   f946d021  ldr  x1, [x1, #0xda0]
PatchSite kStockSites[kMaxSites] = {
        {"isValid",
         {0xf9449c42u, 0xf9409364u, 0x97b5d17fu, 0x9100c2c0u, 0x17f7985bu},
         1,
         {{3, 0x9100c2c0u, 0x910082c0u}, {0, 0, 0}},
         0},
        {"dragGate",
         {0xb840b001u, 0x8b1c8021u, 0x97ffaf65u, 0x372000a0u, 0xaa1603e0u},
         1,
         {{3, 0x372000a0u, 0x14000005u}, {0, 0, 0}},
         0},
        {"existsGate",
         {0x6b16001fu, 0x54000220u, 0x37200200u, 0x9141f761u, 0xf946d021u},
         2,
         {{1, 0x54000220u, kNop}, {2, 0x37200200u, kNop}},
         0},
};

pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
bool g_watchdog_started = false;
bool g_installed = false;

bool IsLauncherProcess() {
    char buf[128] = {};
    int fd = open("/proc/self/cmdline", O_RDONLY | O_CLOEXEC);
    if (fd < 0) return false;
    ssize_t n = read(fd, buf, sizeof(buf) - 1);
    close(fd);
    if (n <= 0) return false;
    buf[n] = '\0';
    return strcmp(buf, kLauncherProcess) == 0;
}

struct ExecRange {
    uintptr_t start;
    uintptr_t end;
};

struct FindCtx {
    uintptr_t base;
    int count;
    ExecRange ranges[8];
    int range_count;
};

int FindLibappCallback(struct dl_phdr_info* info, size_t, void* data) {
    const char* name = info->dlpi_name;
    if (name == nullptr || name[0] == '\0') return 0;
    const char* tail = "libapp.so";
    size_t len = strlen(name);
    size_t tail_len = strlen(tail);
    if (len < tail_len || strcmp(name + len - tail_len, tail) != 0) return 0;
    auto* ctx = static_cast<FindCtx*>(data);
    ctx->count++;
    ctx->base = static_cast<uintptr_t>(info->dlpi_addr);
    // Executable PT_LOAD segments (a page-aligned scan window per segment).
    for (int i = 0; i < info->dlpi_phnum && ctx->range_count < 8; ++i) {
        const auto& ph = info->dlpi_phdr[i];
        if (ph.p_type != PT_LOAD) continue;
        if ((ph.p_flags & PF_X) == 0) continue;
        if (ph.p_memsz == 0) continue;
        uintptr_t start = ctx->base + ph.p_vaddr;
        uintptr_t end = start + ph.p_memsz;
        ctx->ranges[ctx->range_count++] = ExecRange{start, end};
        LOGI("libapp exec range 0x%lx..0x%lx", (unsigned long)start,
             (unsigned long)end);
    }
    return 0;
}

bool WordMatches(const PatchSite& site, int i, uint32_t v) {
    if (v == site.fp[i]) return true;
    for (int p = 0; p < site.patch_count; ++p) {
        if (site.patches[p].index == i && v == site.patches[p].patched) {
            return true;
        }
    }
    return false;
}

// Scans the launcher's executable segments for a site's unique fingerprint.
// Returns the address of fp[0], or 0 when not exactly one match.
uintptr_t FindSiteFp(const FindCtx& ctx, const PatchSite& site) {
    uintptr_t found = 0;
    int matches = 0;
    for (int r = 0; r < ctx.range_count; ++r) {
        uintptr_t addr = ctx.ranges[r].start;
        // Align to a 4-byte instruction boundary.
        addr = (addr + 3u) & ~(uintptr_t)3u;
        uintptr_t end = ctx.ranges[r].end;
        for (; addr + kFingerprintWords * 4 <= end; addr += 4) {
            const auto* word = reinterpret_cast<const uint32_t*>(addr);
            bool ok = true;
            for (int i = 0; i < kFingerprintWords; ++i) {
                uint32_t v = __atomic_load_n(word + i, __ATOMIC_RELAXED);
                if (!WordMatches(site, i, v)) {
                    ok = false;
                    break;
                }
            }
            if (!ok) continue;
            matches++;
            found = addr;
            if (matches > 1) break;
        }
        if (matches > 1) break;
    }
    if (matches != 1) {
        LOGW("site %s fingerprint matches=%d, fail closed", site.name, matches);
        return 0;
    }
    return found;
}

bool WriteCodeWord(uintptr_t addr, uint32_t word) {
    uintptr_t page = addr & ~(kPageSize - 1);
    if (mprotect(reinterpret_cast<void*>(page), kPageSize,
                 PROT_READ | PROT_WRITE | PROT_EXEC) != 0) {
        LOGE("mprotect rwx 0x%lx failed", (unsigned long)page);
        return false;
    }
    __atomic_store_n(reinterpret_cast<uint32_t*>(addr), word, __ATOMIC_SEQ_CST);
    __builtin___clear_cache(reinterpret_cast<char*>(addr),
                            reinterpret_cast<char*>(addr) + 4);
    __atomic_thread_fence(__ATOMIC_SEQ_CST);
    if (mprotect(reinterpret_cast<void*>(page), kPageSize,
                 PROT_READ | PROT_EXEC) != 0) {
        LOGW("mprotect rx 0x%lx failed", (unsigned long)page);
    }
    return __atomic_load_n(reinterpret_cast<uint32_t*>(addr), __ATOMIC_SEQ_CST) == word;
}

bool IsAddressMapped(uintptr_t addr) {
    uintptr_t page = addr & ~(kPageSize - 1);
    unsigned char vec = 0;
    return mincore(reinterpret_cast<void*>(page), kPageSize, &vec) == 0;
}

void* WatchdogMain(void*) {
    for (;;) {
        sleep(5);
        if (!__atomic_load_n(&g_installed, __ATOMIC_ACQUIRE)) continue;
        for (int s = 0; s < kMaxSites; ++s) {
            PatchSite& site = kStockSites[s];
            uintptr_t fp = __atomic_load_n(&site.resolved_fp, __ATOMIC_ACQUIRE);
            if (fp == 0) continue;
            if (!IsAddressMapped(fp)) {
                LOGW("site %s page no longer mapped, stop watching", site.name);
                __atomic_store_n(&site.resolved_fp, (uintptr_t)0, __ATOMIC_RELEASE);
                continue;
            }
            for (int p = 0; p < site.patch_count; ++p) {
                const PatchWord& pw = site.patches[p];
                uintptr_t addr = fp + (uintptr_t)pw.index * 4;
                uint32_t cur = __atomic_load_n(reinterpret_cast<uint32_t*>(addr),
                                               __ATOMIC_SEQ_CST);
                if (cur == pw.patched) continue;
                if (cur == pw.original) {
                    LOGW("site %s word %d reverted, re-patching", site.name,
                         pw.index);
                    if (!WriteCodeWord(addr, pw.patched)) {
                        LOGE("re-patch failed site %s word %d", site.name, pw.index);
                    }
                } else {
                    LOGW("site %s word %d changed unexpectedly: 0x%08x", site.name,
                         pw.index, cur);
                }
            }
        }
    }
    return nullptr;
}

void StartWatchdogLocked() {
    if (g_watchdog_started) return;
    pthread_t thread;
    if (pthread_create(&thread, nullptr, WatchdogMain, nullptr) == 0) {
        pthread_detach(thread);
        g_watchdog_started = true;
    } else {
        LOGE("watchdog thread create failed");
    }
}

void TryInstall() {
    if (!IsLauncherProcess()) return;
    pthread_mutex_lock(&g_lock);
    if (g_installed) {
        pthread_mutex_unlock(&g_lock);
        return;
    }
    FindCtx ctx{};
    dl_iterate_phdr(FindLibappCallback, &ctx);
    if (ctx.count != 1 || ctx.range_count == 0) {
        LOGW("libapp.so mapping count=%d ranges=%d, fail closed", ctx.count,
             ctx.range_count);
        pthread_mutex_unlock(&g_lock);
        return;
    }
    // Locate every site first; require all of them before patching anything.
    uintptr_t fps[kMaxSites] = {};
    for (int s = 0; s < kMaxSites; ++s) {
        fps[s] = FindSiteFp(ctx, kStockSites[s]);
        if (fps[s] == 0) {
            LOGW("site %s not found, fail closed", kStockSites[s].name);
            pthread_mutex_unlock(&g_lock);
            return;
        }
    }
    int patched = 0;
    for (int s = 0; s < kMaxSites; ++s) {
        const PatchSite& site = kStockSites[s];
        for (int p = 0; p < site.patch_count; ++p) {
            const PatchWord& pw = site.patches[p];
            uintptr_t addr = fps[s] + (uintptr_t)pw.index * 4;
            uint32_t cur = __atomic_load_n(reinterpret_cast<uint32_t*>(addr),
                                           __ATOMIC_SEQ_CST);
            if (cur == pw.patched) continue;
            if (cur != pw.original) {
                LOGE("site %s word %d unexpected value 0x%08x", site.name,
                     pw.index, cur);
                continue;
            }
            if (!WriteCodeWord(addr, pw.patched)) {
                LOGE("patch write failed site %s word %d", site.name, pw.index);
                continue;
            }
            patched++;
        }
        __atomic_store_n(&kStockSites[s].resolved_fp, fps[s], __ATOMIC_RELEASE);
        LOGI("site %s fp=0x%lx", site.name, (unsigned long)fps[s]);
    }
    __atomic_store_n(&g_installed, true, __ATOMIC_RELEASE);
    StartWatchdogLocked();
    LOGI("share sites installed, freshly patched words=%d", patched);
    pthread_mutex_unlock(&g_lock);
}

struct NativeAPIEntries {
    uint32_t version;
    int (*hookFunc)(void*, void*, void**);
    int (*unhookFunc)(void*);
};

typedef void (*NativeOnModuleLoaded)(const char*, void*);

void OnLibraryLoaded(const char* name, void*) {
    if (name == nullptr) return;
    if (strstr(name, "libapp.so") == nullptr) return;
    TryInstall();
}

}  // namespace

extern "C" __attribute__((visibility("default"), used))
NativeOnModuleLoaded native_init(const NativeAPIEntries*) {
    LOGI("native_init in %s", IsLauncherProcess() ? "launcher" : "spawner/other");
    // The Dart image may already be mapped before LSPosed calls native_init;
    // TryInstall() is idempotent and simply returns when the process is not
    // the launcher.
    TryInstall();
    return OnLibraryLoaded;
}