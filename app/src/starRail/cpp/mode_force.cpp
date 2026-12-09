// Forces Star Rail to start in controller (gamepad) mode on Android.
//
// Star Rail keeps the input mode in a plain static bool inside libil2cpp.so.
// It defaults to false (touch UI) on every cold start and is only set when the
// player selects the controller mode in the settings, which then reloads the
// game in-process. Writing the bool before the client builds its UI makes a
// fresh launch start with the controller interface instead.
//
// The two helper functions below are the compiler generated accessor of that
// static field, so the field address is derived from the accessor instead of
// being hard coded. Both the accessor code and the derived address are checked
// against the verified 4.7.0 build before anything is written.

#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>
#include <link.h>
#include <pthread.h>
#include <unistd.h>
#include <cstdint>
#include <cstring>
#include <string>
#include <sys/uio.h>

namespace {
constexpr char tag[] = "silverwolf-glove";

// Star Rail 4.7.0 (CN, arm64-v8a) accessor of the controller mode flag.
constexpr uintptr_t getterRva = 0xaed1254;
constexpr uint8_t getterHead[16] = {
        0xfe, 0x0f, 0x1f, 0xf8, 0x48, 0x46, 0x08, 0x90,
        0x08, 0x6d, 0x47, 0x39, 0xa8, 0x00, 0x00, 0x35};
constexpr uintptr_t setterRva = 0xaed1290;
constexpr uint8_t setterHead[16] = {
        0xfe, 0x4f, 0xbf, 0xa9, 0x48, 0x46, 0x08, 0x90,
        0xf3, 0x03, 0x00, 0x2a, 0x08, 0x71, 0x47, 0x39};

constexpr long forceMillis = 120000;
constexpr int forceIntervalMillis = 20;
constexpr uint8_t controllerMode = 1;

uintptr_t imageBase = 0;
uint8_t* modeFlag = nullptr;

int findIl2Cpp(dl_phdr_info* info, size_t, void*) {
    if (!info->dlpi_name) return 0;
    const char* tail = std::strrchr(info->dlpi_name, '/');
    const char* name = tail ? tail + 1 : info->dlpi_name;
    if (std::strcmp(name, "libil2cpp.so") != 0) return 0;
    imageBase = info->dlpi_addr;
    return 1;
}

bool readCode(uintptr_t rva, void* destination, size_t size) {
    std::memcpy(destination, reinterpret_cast<void*>(imageBase + rva), size);
    return true;
}

// adrp Xd, page -> page address, or 0 when the instruction is not an adrp.
uintptr_t decodeAdrp(uint32_t instruction, uintptr_t pc) {
    if ((instruction & 0x9f000000u) != 0x90000000u) return 0;
    const uintptr_t immlo = (instruction >> 29) & 3u;
    const uintptr_t immhi = (instruction >> 5) & 0x7ffffu;
    uintptr_t imm = (immhi << 2) | immlo;
    if (imm & (1u << 20)) imm -= (1u << 21);
    return (pc & ~static_cast<uintptr_t>(0xfff)) + (imm << 12);
}

bool resolveFlag() {
    uint8_t head[16];
    readCode(getterRva, head, sizeof(head));
    if (std::memcmp(head, getterHead, sizeof(head)) != 0) {
        __android_log_print(ANDROID_LOG_WARN, tag, "Controller mode getter changed; feature disabled");
        return false;
    }
    readCode(setterRva, head, sizeof(head));
    if (std::memcmp(head, setterHead, sizeof(head)) != 0) {
        __android_log_print(ANDROID_LOG_WARN, tag, "Controller mode setter changed; feature disabled");
        return false;
    }
    uint32_t pageInstruction = 0, loadInstruction = 0;
    readCode(getterRva + 0x10, &pageInstruction, sizeof(pageInstruction));
    readCode(getterRva + 0x14, &loadInstruction, sizeof(loadInstruction));
    const uintptr_t page = decodeAdrp(pageInstruction, imageBase + getterRva + 0x10);
    if ((loadInstruction & 0xffc00000u) != 0x39400000u) return false;  // ldrb
    const uintptr_t offset = (loadInstruction >> 10) & 0xfffu;
    const uintptr_t address = page + offset;
    if (page == 0 || address < imageBase + 0x1b000000ULL || address > imageBase + 0x1d000000ULL) {
        __android_log_print(ANDROID_LOG_WARN, tag, "Controller mode flag outside the expected data");
        return false;
    }
    modeFlag = reinterpret_cast<uint8_t*>(address);
    return true;
}

void* forceThread(void*) {
    uintptr_t waited = 0;
    while (!imageBase && waited < 60000) {
        dl_iterate_phdr(findIl2Cpp, nullptr);
        if (imageBase) break;
        usleep(10 * 1000);
        waited += 10;
    }
    if (!imageBase || !resolveFlag()) return nullptr;
    __android_log_print(ANDROID_LOG_INFO, tag, "Controller mode flag at libil2cpp + 0x%zx",
                        reinterpret_cast<uintptr_t>(modeFlag) - imageBase);
    long elapsed = 0;
    bool wrote = false;
    while (elapsed < forceMillis) {
        if (*modeFlag != controllerMode) {
            *modeFlag = controllerMode;
            wrote = true;
        }
        usleep(forceIntervalMillis * 1000);
        elapsed += forceIntervalMillis;
    }
    __android_log_print(ANDROID_LOG_INFO, tag, "Controller mode %s, value=%u",
                        wrote ? "applied" : "already set", static_cast<unsigned>(*modeFlag));
    return nullptr;
}
}  // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_silverwolf_glove_ModeForce_nativeStart(JNIEnv*, jclass) {
    pthread_t thread;
    if (pthread_create(&thread, nullptr, forceThread, nullptr) != 0) return -1;
    pthread_detach(thread);
    return 0;
}



namespace {
constexpr int dialogueState = -300;
constexpr int currencyWarsSettlementState = -310;
constexpr int musicAlbumState = -320;
constexpr int mazeMiniGameState = -330;

bool readMemory(uintptr_t address, void* destination, size_t size) {
    iovec local{destination, size};
    iovec remote{reinterpret_cast<void*>(address), size};
    return process_vm_readv(getpid(), &local, 1, &remote, 1, 0) == static_cast<ssize_t>(size);
}

bool looksLikeHeap(uintptr_t value) {
    return value >= 0x1000000000ULL && value < 0x0000800000000000ULL && (value & 7) == 0;
}

std::string readCString(uintptr_t address) {
    char buffer[96]{};
    if (!readMemory(address, buffer, sizeof(buffer) - 1)) return std::string();
    std::string text;
    for (size_t i = 0; i < sizeof(buffer) - 1 && buffer[i]; i++) {
        unsigned char c = static_cast<unsigned char>(buffer[i]);
        if (c < 0x20 || c > 0x7e) return std::string();
        text.push_back(static_cast<char>(c));
    }
    return text;
}

std::string classNameOf(uintptr_t object) {
    uintptr_t klass = 0;
    if (!looksLikeHeap(object) || !readMemory(object, &klass, sizeof(klass))) return std::string();
    if (!looksLikeHeap(klass)) return std::string();
    uintptr_t name = 0;
    if (!readMemory(klass + 0x58, &name, sizeof(name)) || !looksLikeHeap(name)) return std::string();
    return readCString(name);
}

std::string controllerName(uintptr_t ui) {
    uintptr_t controller = 0;
    if (!readMemory(ui + 0x70, &controller, sizeof(controller)) || !looksLikeHeap(controller)) return {};
    uintptr_t nameObject = 0;
    if (!readMemory(controller + 0x10, &nameObject, sizeof(nameObject)) || !looksLikeHeap(nameObject)) return {};
    int32_t length = 0;
    uint16_t units[80];
    if (!readMemory(nameObject + 0x10, &length, sizeof(length)) || length < 1 || length > 80) return {};
    if (classNameOf(nameObject) != "String" || !readMemory(nameObject + 0x14, units, length * sizeof(units[0]))) return {};
    std::string text;
    for (int32_t index = 0; index < length; index++) {
        uint16_t unit = units[index];
        if (unit < 0x20 || unit > 0x7e) return {};
        text.push_back(static_cast<char>(unit));
    }
    return text;
}
}  // namespace

// The client keeps the current page in UIManager+0x118 (0 = open world, 1..N =
// full screen page) and only brings its main camera up once the world is
// loaded: CameraManager+0x168 stays 0 on the splash and login screens.
// Returns 0 only when the open world is interactive and no page is open.
extern "C" JNIEXPORT jint JNICALL
Java_com_silverwolf_glove_ModeForce_nativeWorldState(JNIEnv*, jclass) {
    if (!imageBase) dl_iterate_phdr(findIl2Cpp, nullptr);
    if (!imageBase) return -1;
    uintptr_t root = 0;
    if (!readMemory(imageBase + 0x1b7b8548, &root, sizeof(root)) || !looksLikeHeap(root)) return -2;
    uintptr_t ui = 0;
    if (!readMemory(root + 0x1558, &ui, sizeof(ui)) || !looksLikeHeap(ui)) return -3;
    if (classNameOf(ui) != "UIManager") return -4;
    int32_t page = 0;
    if (!readMemory(ui + 0x118, &page, sizeof(page))) return -5;
    if (page < 0 || page > 64) return -6;
    const std::string controller = controllerName(ui);
    if (controller == "TalkDialog") return dialogueState;
    if (controller == "GridFightSettlePage" || controller == "GridFightDivisionSettlePage") {
        return currencyWarsSettlementState;
    }
    if (controller == "MusicAlbumMainPage") return musicAlbumState;
    if (controller == "MazeMiniGameMainPage") return mazeMiniGameState;
    if (page != 0) return page;
    uintptr_t camera = 0;
    if (!readMemory(root + 0x1400, &camera, sizeof(camera)) || !looksLikeHeap(camera)) return -7;
    if (classNameOf(camera) != "CameraManager") return -8;
    uint64_t handle = 0;
    if (!readMemory(camera + 0x168, &handle, sizeof(handle))) return -9;
    if (handle == 0) return -200;  // splash or login screen, main camera not up
    uintptr_t phases = 0;
    if (!readMemory(root + 0x13a8, &phases, sizeof(phases)) || !looksLikeHeap(phases)) return -10;
    if (classNameOf(phases) != "GamePhaseManager") return -11;
    // The current phase object identifies the mode: AdventurePhase while the
    // player walks the open world, BattleGamePhase (and others) otherwise.
    uintptr_t phase = 0;
    if (!readMemory(phases + 0x10, &phase, sizeof(phase)) || !looksLikeHeap(phase)) return -12;
    if (classNameOf(phase) != "AdventurePhase") return -400;
    return 0;
}


extern "C" JNIEXPORT jstring JNICALL
Java_com_silverwolf_glove_ModeForce_nativeControllerName(JNIEnv* env, jclass) {
    if (!imageBase) dl_iterate_phdr(findIl2Cpp, nullptr);
    uintptr_t root = 0, ui = 0;
    if (!imageBase || !readMemory(imageBase + 0x1b7b8548, &root, sizeof(root)) || !looksLikeHeap(root) ||
        !readMemory(root + 0x1558, &ui, sizeof(ui)) || !looksLikeHeap(ui)) return env->NewStringUTF("");
    return env->NewStringUTF(controllerName(ui).c_str());
}


// LSPosed native hook bridge: the module APK lists this library in
// assets/native_init and loads it with System.loadLibrary, so LSPosed calls
// native_init() and hands over its inline hook helpers (shadowhook based: they
// allocate their own executable memory, which works under untrusted_app where
// mprotect(RX) is refused). The returned callback is invoked for every library
// the game loads afterwards, so the hooking of libil2cpp can wait for it.
struct NativeApiEntries {
    uint32_t version;
    int (*hook_func)(void*, void*, void**);
    int (*unhook_func)(void*);
};
using ModuleLoaded = void (*)(const char*, void*);

namespace {

int (*hookFunction)(void*, void*, void**) = nullptr;
int (*unhookFunction)(void*) = nullptr;
bool nativeInitCalled = false;
volatile bool il2cppSeen = false;

// Hooking a function of this very library proves the bridge works without
// touching any game code: probeTarget(1) returns 2, the hooked call returns 20,
// and after unhooking it returns 2 again.
volatile int probeSeed = 0;
__attribute__((noinline)) int probeTarget(int value) { return value + 1 + probeSeed; }
int (*probeOriginal)(int) = nullptr;
int probeReplacement(int value) {
    const int original = probeOriginal ? probeOriginal(value) : -100;
    return original * 10;
}
// 0 = not run, 1 = hook failed, 2 = hook works, 3 = hook and unhook work.
int hookSelfTest = 0;

constexpr int hookStateInitCalled = 1;
constexpr int hookStateHasHook = 2;
constexpr int hookStateHasUnhook = 4;
constexpr int hookStateHookWorks = 8;
constexpr int hookStateUnhookWorks = 16;
constexpr int hookStateIl2cppSeen = 32;

int hookState() {
    int state = 0;
    if (nativeInitCalled) state |= hookStateInitCalled;
    if (hookFunction) state |= hookStateHasHook;
    if (unhookFunction) state |= hookStateHasUnhook;
    if (hookSelfTest >= 2) state |= hookStateHookWorks;
    if (hookSelfTest == 3) state |= hookStateUnhookWorks;
    if (il2cppSeen) state |= hookStateIl2cppSeen;
    return state;
}

void runHookSelfTest() {
    if (hookSelfTest != 0 || !hookFunction) return;
    const int before = probeTarget(1);
    if (hookFunction(reinterpret_cast<void*>(&probeTarget),
                     reinterpret_cast<void*>(&probeReplacement),
                     reinterpret_cast<void**>(&probeOriginal)) != 0) {
        hookSelfTest = 1;
        __android_log_print(ANDROID_LOG_WARN, tag, "hook bridge self-test: hookFunction refused probeTarget");
        return;
    }
    const int hooked = probeTarget(1);
    hookSelfTest = hooked == 20 ? 2 : 1;
    int restored = -1;
    if (unhookFunction && unhookFunction(reinterpret_cast<void*>(&probeTarget)) == 0) {
        restored = probeTarget(1);
        if (hookSelfTest == 2 && restored == before) hookSelfTest = 3;
    }
    __android_log_print(ANDROID_LOG_INFO, tag,
                        "hook bridge self-test: before=%d hooked=%d restored=%d state=%d",
                        before, hooked, restored, hookSelfTest);
}

void onModuleLoaded(const char* name, void* handle) {
    if (!name) return;
    __android_log_print(ANDROID_LOG_INFO, tag, "native library loaded: %s", name);
    if (std::strstr(name, "libil2cpp.so")) il2cppSeen = true;
    (void) handle;
}
}  // namespace

extern "C" __attribute__((visibility("default"), used)) ModuleLoaded native_init(const NativeApiEntries* api) {
    if (!api || !api->hook_func) {
        __android_log_print(ANDROID_LOG_WARN, tag, "native_init without hook entries");
        return nullptr;
    }
    nativeInitCalled = true;
    hookFunction = api->hook_func;
    unhookFunction = api->unhook_func;
    __android_log_print(ANDROID_LOG_INFO, tag, "native_init version=%u hook=%p unhook=%p",
                        api->version, reinterpret_cast<void*>(api->hook_func),
                        reinterpret_cast<void*>(api->unhook_func));
    return onModuleLoaded;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_silverwolf_glove_ModeForce_nativeSelfTest(JNIEnv*, jclass) {
    runHookSelfTest();
    return hookState();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_silverwolf_glove_ModeForce_nativeHookState(JNIEnv*, jclass) {
    return hookState();
}
