/*
 * h18_ptrshim - Clean-room open-source version.dll proxy & WM_POINTER shim
 * for running Unity 6 (6000.x) Windows games on Wine 10.x (Wine Bug #53847).
 *
 * SPDX-License-Identifier: MIT
 *
 * How it works:
 * 1. Proxies all 17 standard version.dll exports to Wine's builtin
 *    C:\windows\system32\version.dll (lazy-loaded outside DllMain loader lock,
 *    with recursion protection).
 * 2. Uses Box64-safe PE IAT hooking (no inline code patching of user32.dll) on
 *    the main executable, UnityPlayer.dll, GameAssembly.dll, and
 *    mono-2.0-bdwgc.dll to intercept GetProcAddress and static imports for
 *    Win8+ pointer APIs (EnableMouseInPointer, IsMouseInPointerEnabled,
 *    GetPointerType, GetPointerInfo*, GetPointerFrameInfo*, GetPointerCursorId,
 *    GetPointerDevices, GetPointerTouchInfo*, GetPointerPenInfo*,
 *    SkipPointerFrameMessages) as well as DefWindowProcW/A.
 * 3. When EnableMouseInPointer(TRUE) is called, installs a WH_GETMESSAGE hook
 *    that translates WM_MOUSE* messages into WM_POINTER* messages with accurate
 *    screen coordinates, button state transitions, and POINTER_INFO tracking.
 * 4. By default ("replace" mode), rewrites WM_MOUSE* in-place to WM_POINTER*
 *    and stashes the original WM_MOUSE* in TLS. If Unity passes WM_POINTER* to
 *    DefWindowProcW/A, it promotes the stashed WM_MOUSE* back to the window
 *    procedure once (matching real Windows behavior). Setting
 *    H18_PTRSHIM_MODE=dual instead sends WM_POINTER* synchronously and leaves
 *    the original WM_MOUSE* intact.
 * 5. Setting H18_PTRSHIM_LOG=1 writes trace logs to G:\h18_ptrshim.log.
 */

#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <stdint.h>
#include <stdarg.h>
#include <string.h>

/* Marker read by UnityPointerShimManager to distinguish our shim from mods. */
__attribute__((used))
static const char H18_PTRSHIM_MARKER[] = "H18_PTRSHIM_MARKER_V1";

/* ------------------------------------------------------------------------- */
/* Win8+ WM_POINTER ABI definitions (guarded against newer MinGW headers)    */
/* ------------------------------------------------------------------------- */

#define H18_MOUSE_POINTER_ID 1u

#define H18_PT_POINTER  1u
#define H18_PT_TOUCH    2u
#define H18_PT_PEN      3u
#define H18_PT_MOUSE    4u
#define H18_PT_TOUCHPAD 5u

#ifndef WM_POINTERUPDATE
#define WM_POINTERUPDATE         0x0245
#define WM_POINTERDOWN           0x0246
#define WM_POINTERUP             0x0247
#define WM_POINTERENTER          0x0249
#define WM_POINTERLEAVE          0x024A
#define WM_POINTERWHEEL          0x024E
#define WM_POINTERHWHEEL         0x024F
#endif

#ifndef POINTER_MESSAGE_FLAG_NEW
#define POINTER_MESSAGE_FLAG_NEW           0x00000001u
#define POINTER_MESSAGE_FLAG_INRANGE       0x00000002u
#define POINTER_MESSAGE_FLAG_INCONTACT     0x00000004u
#define POINTER_MESSAGE_FLAG_FIRSTBUTTON   0x00000010u
#define POINTER_MESSAGE_FLAG_SECONDBUTTON  0x00000020u
#define POINTER_MESSAGE_FLAG_THIRDBUTTON   0x00000040u
#define POINTER_MESSAGE_FLAG_FOURTHBUTTON  0x00000080u
#define POINTER_MESSAGE_FLAG_FIFTHBUTTON   0x00000100u
#define POINTER_MESSAGE_FLAG_PRIMARY       0x00002000u
#define POINTER_MESSAGE_FLAG_CONFIDENCE    0x00004000u
#define POINTER_MESSAGE_FLAG_CANCELED      0x00008000u
#endif

#ifndef POINTER_FLAG_UPDATE
#define POINTER_FLAG_DOWN          0x00010000u
#define POINTER_FLAG_UPDATE        0x00020000u
#define POINTER_FLAG_UP            0x00040000u
#define POINTER_FLAG_WHEEL         0x00080000u
#define POINTER_FLAG_HWHEEL        0x00100000u
#endif

#ifndef WM_MOUSEHWHEEL
#define WM_MOUSEHWHEEL 0x020E
#endif
#ifndef WM_XBUTTONDOWN
#define WM_XBUTTONDOWN 0x020B
#define WM_XBUTTONUP   0x020C
#endif
#ifndef MK_XBUTTON1
#define MK_XBUTTON1 0x0020
#define MK_XBUTTON2 0x0040
#endif
#ifndef XBUTTON1
#define XBUTTON1 0x0001
#define XBUTTON2 0x0002
#endif

enum H18ButtonChangeType {
    H18_BTN_NONE = 0,
    H18_BTN_FIRST_DOWN = 1,
    H18_BTN_FIRST_UP = 2,
    H18_BTN_SECOND_DOWN = 3,
    H18_BTN_SECOND_UP = 4,
    H18_BTN_THIRD_DOWN = 5,
    H18_BTN_THIRD_UP = 6,
    H18_BTN_FOURTH_DOWN = 7,
    H18_BTN_FOURTH_UP = 8,
    H18_BTN_FIFTH_DOWN = 9,
    H18_BTN_FIFTH_UP = 10
};

typedef struct H18PointerInfo {
    UINT32 pointerType;
    UINT32 pointerId;
    UINT32 frameId;
    UINT32 pointerFlags;
    HANDLE sourceDevice;
    HWND   hwndTarget;
    POINT  ptPixelLocation;
    POINT  ptHimetricLocation;
    POINT  ptPixelLocationRaw;
    POINT  ptHimetricLocationRaw;
    DWORD  dwTime;
    UINT32 historyCount;
    INT32  InputData;
    DWORD  dwKeyStates;
    UINT64 PerformanceCount;
    INT32  ButtonChangeType;
} H18PointerInfo;

#if defined(__x86_64__) || defined(_M_X64)
_Static_assert(sizeof(H18PointerInfo) == 96, "H18PointerInfo x64 size must be 96 bytes");
#endif

typedef struct H18PendingMouse {
    BOOL   active;
    HWND   hwnd;
    UINT   ptrMsg;
    UINT   origMsg;
    WPARAM origWParam;
    LPARAM origLParam;
} H18PendingMouse;

typedef struct H18ThreadHook {
    DWORD tid;
    HHOOK hHook;
} H18ThreadHook;

/* ------------------------------------------------------------------------- */
/* Global state                                                              */
/* ------------------------------------------------------------------------- */

static HMODULE g_self_module = NULL;
static INIT_ONCE g_real_ver_once = INIT_ONCE_STATIC_INIT;
static HMODULE g_real_ver_module = NULL;

static CRITICAL_SECTION g_lock;
static BOOL g_lock_ready = FALSE;

static volatile LONG g_mouse_in_pointer_enabled = 0;
static volatile LONG g_log_checked = 0;
static volatile LONG g_log_enabled = 0;
static volatile LONG g_dual_mode = 0;

static volatile LONG g_frame_id = 1;
static DWORD g_buttons_mask = 0;
static HWND g_entered_hwnd = NULL;
static H18PointerInfo g_last_info;
static UINT g_cached_dpi_x = 96;
static UINT g_cached_dpi_y = 96;

static DWORD g_tls_pending = TLS_OUT_OF_INDEXES;

#define MAX_PATCHED_MODULES 16
static HMODULE g_patched_modules[MAX_PATCHED_MODULES];
static int g_patched_count = 0;

#define MAX_THREAD_HOOKS 32
static H18ThreadHook g_thread_hooks[MAX_THREAD_HOOKS];
static int g_thread_hook_count = 0;

typedef FARPROC (WINAPI *PFN_GetProcAddress)(HMODULE, LPCSTR);
typedef LRESULT (WINAPI *PFN_DefWindowProcW)(HWND, UINT, WPARAM, LPARAM);
typedef LRESULT (WINAPI *PFN_DefWindowProcA)(HWND, UINT, WPARAM, LPARAM);

static PFN_GetProcAddress g_orig_GetProcAddress = NULL;
static PFN_DefWindowProcW g_orig_DefWindowProcW = NULL;
static PFN_DefWindowProcA g_orig_DefWindowProcA = NULL;

static void install_iat_hooks_all(void);

/* ------------------------------------------------------------------------- */
/* Optional file logger (enabled only when H18_PTRSHIM_LOG=1)                */
/* ------------------------------------------------------------------------- */

static void check_env_flags(void) {
    if (InterlockedCompareExchange(&g_log_checked, 1, 0) == 0) {
        char buf[32];
        DWORD n = GetEnvironmentVariableA("H18_PTRSHIM_LOG", buf, sizeof(buf));
        if (n > 0 && buf[0] == '1') {
            InterlockedExchange(&g_log_enabled, 1);
        }
        n = GetEnvironmentVariableA("H18_PTRSHIM_MODE", buf, sizeof(buf));
        if (n > 0 && (buf[0] == 'd' || buf[0] == 'D')) {
            InterlockedExchange(&g_dual_mode, 1);
        }
    }
}

static void shim_log(const char *fmt, ...) {
    check_env_flags();
    if (!g_log_enabled) return;

    char line[512];
    int prefix_len = wsprintfA(line, "[h18_ptrshim tid=%lu] ", (unsigned long)GetCurrentThreadId());
    if (prefix_len < 0) prefix_len = 0;

    va_list ap;
    va_start(ap, fmt);
    int msg_len = wvsprintfA(line + prefix_len, fmt, ap);
    va_end(ap);
    if (msg_len < 0) msg_len = 0;

    DWORD total = (DWORD)(prefix_len + msg_len);
    if (total + 2 < sizeof(line)) {
        line[total++] = '\r';
        line[total++] = '\n';
    }

    HANDLE hFile = CreateFileW(L"G:\\h18_ptrshim.log", FILE_APPEND_DATA,
                               FILE_SHARE_READ | FILE_SHARE_WRITE,
                               NULL, OPEN_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (hFile != INVALID_HANDLE_VALUE) {
        DWORD written = 0;
        WriteFile(hFile, line, total, &written, NULL);
        CloseHandle(hFile);
    }
}

/* ------------------------------------------------------------------------- */
/* Real version.dll lazy loader & 17 forwarded exports                       */
/* ------------------------------------------------------------------------- */

typedef BOOL  (WINAPI *PFN_GetFileVersionInfoA)(LPCSTR, DWORD, DWORD, LPVOID);
typedef BOOL  (WINAPI *PFN_GetFileVersionInfoW)(LPCWSTR, DWORD, DWORD, LPVOID);
typedef DWORD (WINAPI *PFN_GetFileVersionInfoSizeA)(LPCSTR, LPDWORD);
typedef DWORD (WINAPI *PFN_GetFileVersionInfoSizeW)(LPCWSTR, LPDWORD);
typedef BOOL  (WINAPI *PFN_GetFileVersionInfoExA)(DWORD, LPCSTR, DWORD, DWORD, LPVOID);
typedef BOOL  (WINAPI *PFN_GetFileVersionInfoExW)(DWORD, LPCWSTR, DWORD, DWORD, LPVOID);
typedef DWORD (WINAPI *PFN_GetFileVersionInfoSizeExA)(DWORD, LPCSTR, LPDWORD);
typedef DWORD (WINAPI *PFN_GetFileVersionInfoSizeExW)(DWORD, LPCWSTR, LPDWORD);
typedef int   (WINAPI *PFN_GetFileVersionInfoByHandle)(int, HANDLE, LPVOID*, PUINT);
typedef DWORD (WINAPI *PFN_VerFindFileA)(DWORD, LPSTR, LPSTR, LPSTR, LPSTR, PUINT, LPSTR, PUINT);
typedef DWORD (WINAPI *PFN_VerFindFileW)(DWORD, LPWSTR, LPWSTR, LPWSTR, LPWSTR, PUINT, LPWSTR, PUINT);
typedef DWORD (WINAPI *PFN_VerInstallFileA)(DWORD, LPSTR, LPSTR, LPSTR, LPSTR, LPSTR, LPSTR, PUINT);
typedef DWORD (WINAPI *PFN_VerInstallFileW)(DWORD, LPWSTR, LPWSTR, LPWSTR, LPWSTR, LPWSTR, LPWSTR, PUINT);
typedef DWORD (WINAPI *PFN_VerLanguageNameA)(DWORD, LPSTR, DWORD);
typedef DWORD (WINAPI *PFN_VerLanguageNameW)(DWORD, LPWSTR, DWORD);
typedef BOOL  (WINAPI *PFN_VerQueryValueA)(LPCVOID, LPCSTR, LPVOID*, PUINT);
typedef BOOL  (WINAPI *PFN_VerQueryValueW)(LPCVOID, LPCWSTR, LPVOID*, PUINT);

static PFN_GetFileVersionInfoA        g_fn_GetFileVersionInfoA = NULL;
static PFN_GetFileVersionInfoW        g_fn_GetFileVersionInfoW = NULL;
static PFN_GetFileVersionInfoSizeA    g_fn_GetFileVersionInfoSizeA = NULL;
static PFN_GetFileVersionInfoSizeW    g_fn_GetFileVersionInfoSizeW = NULL;
static PFN_GetFileVersionInfoExA      g_fn_GetFileVersionInfoExA = NULL;
static PFN_GetFileVersionInfoExW      g_fn_GetFileVersionInfoExW = NULL;
static PFN_GetFileVersionInfoSizeExA  g_fn_GetFileVersionInfoSizeExA = NULL;
static PFN_GetFileVersionInfoSizeExW  g_fn_GetFileVersionInfoSizeExW = NULL;
static PFN_GetFileVersionInfoByHandle g_fn_GetFileVersionInfoByHandle = NULL;
static PFN_VerFindFileA               g_fn_VerFindFileA = NULL;
static PFN_VerFindFileW               g_fn_VerFindFileW = NULL;
static PFN_VerInstallFileA            g_fn_VerInstallFileA = NULL;
static PFN_VerInstallFileW            g_fn_VerInstallFileW = NULL;
static PFN_VerLanguageNameA           g_fn_VerLanguageNameA = NULL;
static PFN_VerLanguageNameW           g_fn_VerLanguageNameW = NULL;
static PFN_VerQueryValueA             g_fn_VerQueryValueA = NULL;
static PFN_VerQueryValueW             g_fn_VerQueryValueW = NULL;

static FARPROC real_get_proc(HMODULE mod, const char *name) {
    if (g_orig_GetProcAddress) return g_orig_GetProcAddress(mod, name);
    return GetProcAddress(mod, name);
}

static BOOL CALLBACK init_real_version_cb(PINIT_ONCE once, PVOID param, PVOID *ctx) {
    (void)once; (void)param; (void)ctx;
    WCHAR sys_path[MAX_PATH];
    UINT len = GetSystemDirectoryW(sys_path, MAX_PATH);
    HMODULE mod = NULL;

    if (len > 0 && len + 13 < MAX_PATH) {
        lstrcatW(sys_path, L"\\version.dll");
        mod = LoadLibraryExW(sys_path, NULL, LOAD_WITH_ALTERED_SEARCH_PATH);
    }
    if (!mod) {
        mod = LoadLibraryExW(L"C:\\windows\\system32\\version.dll", NULL, LOAD_WITH_ALTERED_SEARCH_PATH);
    }

    if (mod == g_self_module) {
        shim_log("WARNING: system version.dll resolved to self; refusing recursion");
        mod = NULL;
    }

    g_real_ver_module = mod;
    if (mod) {
        g_fn_GetFileVersionInfoA        = (PFN_GetFileVersionInfoA)       (void*)real_get_proc(mod, "GetFileVersionInfoA");
        g_fn_GetFileVersionInfoW        = (PFN_GetFileVersionInfoW)       (void*)real_get_proc(mod, "GetFileVersionInfoW");
        g_fn_GetFileVersionInfoSizeA    = (PFN_GetFileVersionInfoSizeA)   (void*)real_get_proc(mod, "GetFileVersionInfoSizeA");
        g_fn_GetFileVersionInfoSizeW    = (PFN_GetFileVersionInfoSizeW)   (void*)real_get_proc(mod, "GetFileVersionInfoSizeW");
        g_fn_GetFileVersionInfoExA      = (PFN_GetFileVersionInfoExA)     (void*)real_get_proc(mod, "GetFileVersionInfoExA");
        g_fn_GetFileVersionInfoExW      = (PFN_GetFileVersionInfoExW)     (void*)real_get_proc(mod, "GetFileVersionInfoExW");
        g_fn_GetFileVersionInfoSizeExA  = (PFN_GetFileVersionInfoSizeExA) (void*)real_get_proc(mod, "GetFileVersionInfoSizeExA");
        g_fn_GetFileVersionInfoSizeExW  = (PFN_GetFileVersionInfoSizeExW) (void*)real_get_proc(mod, "GetFileVersionInfoSizeExW");
        g_fn_GetFileVersionInfoByHandle = (PFN_GetFileVersionInfoByHandle)(void*)real_get_proc(mod, "GetFileVersionInfoByHandle");
        g_fn_VerFindFileA               = (PFN_VerFindFileA)              (void*)real_get_proc(mod, "VerFindFileA");
        g_fn_VerFindFileW               = (PFN_VerFindFileW)              (void*)real_get_proc(mod, "VerFindFileW");
        g_fn_VerInstallFileA            = (PFN_VerInstallFileA)           (void*)real_get_proc(mod, "VerInstallFileA");
        g_fn_VerInstallFileW            = (PFN_VerInstallFileW)           (void*)real_get_proc(mod, "VerInstallFileW");
        g_fn_VerLanguageNameA           = (PFN_VerLanguageNameA)          (void*)real_get_proc(mod, "VerLanguageNameA");
        g_fn_VerLanguageNameW           = (PFN_VerLanguageNameW)          (void*)real_get_proc(mod, "VerLanguageNameW");
        g_fn_VerQueryValueA             = (PFN_VerQueryValueA)            (void*)real_get_proc(mod, "VerQueryValueA");
        g_fn_VerQueryValueW             = (PFN_VerQueryValueW)            (void*)real_get_proc(mod, "VerQueryValueW");
        shim_log("Loaded real version.dll ok");
    } else {
        shim_log("ERROR: failed loading real version.dll err=%lu", (unsigned long)GetLastError());
    }
    return TRUE;
}

static void ensure_real_version(void) {
    InitOnceExecuteOnce(&g_real_ver_once, init_real_version_cb, NULL, NULL);
    /* Re-run idempotently so late-loaded UnityPlayer.dll/GameAssembly.dll get hooked. */
    install_iat_hooks_all();
}

BOOL WINAPI GetFileVersionInfoA(LPCSTR lptstrFilename, DWORD dwHandle, DWORD dwLen, LPVOID lpData) {
    ensure_real_version();
    return g_fn_GetFileVersionInfoA ? g_fn_GetFileVersionInfoA(lptstrFilename, dwHandle, dwLen, lpData) : FALSE;
}

BOOL WINAPI GetFileVersionInfoW(LPCWSTR lptstrFilename, DWORD dwHandle, DWORD dwLen, LPVOID lpData) {
    ensure_real_version();
    return g_fn_GetFileVersionInfoW ? g_fn_GetFileVersionInfoW(lptstrFilename, dwHandle, dwLen, lpData) : FALSE;
}

DWORD WINAPI GetFileVersionInfoSizeA(LPCSTR lptstrFilename, LPDWORD lpdwHandle) {
    ensure_real_version();
    return g_fn_GetFileVersionInfoSizeA ? g_fn_GetFileVersionInfoSizeA(lptstrFilename, lpdwHandle) : 0;
}

DWORD WINAPI GetFileVersionInfoSizeW(LPCWSTR lptstrFilename, LPDWORD lpdwHandle) {
    ensure_real_version();
    return g_fn_GetFileVersionInfoSizeW ? g_fn_GetFileVersionInfoSizeW(lptstrFilename, lpdwHandle) : 0;
}

BOOL WINAPI GetFileVersionInfoExA(DWORD dwFlags, LPCSTR lpwstrFilename, DWORD dwHandle, DWORD dwLen, LPVOID lpData) {
    ensure_real_version();
    return g_fn_GetFileVersionInfoExA ? g_fn_GetFileVersionInfoExA(dwFlags, lpwstrFilename, dwHandle, dwLen, lpData) : FALSE;
}

BOOL WINAPI GetFileVersionInfoExW(DWORD dwFlags, LPCWSTR lpwstrFilename, DWORD dwHandle, DWORD dwLen, LPVOID lpData) {
    ensure_real_version();
    return g_fn_GetFileVersionInfoExW ? g_fn_GetFileVersionInfoExW(dwFlags, lpwstrFilename, dwHandle, dwLen, lpData) : FALSE;
}

DWORD WINAPI GetFileVersionInfoSizeExA(DWORD dwFlags, LPCSTR lpwstrFilename, LPDWORD lpdwHandle) {
    ensure_real_version();
    return g_fn_GetFileVersionInfoSizeExA ? g_fn_GetFileVersionInfoSizeExA(dwFlags, lpwstrFilename, lpdwHandle) : 0;
}

DWORD WINAPI GetFileVersionInfoSizeExW(DWORD dwFlags, LPCWSTR lpwstrFilename, LPDWORD lpdwHandle) {
    ensure_real_version();
    return g_fn_GetFileVersionInfoSizeExW ? g_fn_GetFileVersionInfoSizeExW(dwFlags, lpwstrFilename, lpdwHandle) : 0;
}

int WINAPI GetFileVersionInfoByHandle(int flags, HANDLE hFile, LPVOID *data, PUINT len) {
    ensure_real_version();
    return g_fn_GetFileVersionInfoByHandle ? g_fn_GetFileVersionInfoByHandle(flags, hFile, data, len) : 0;
}

DWORD WINAPI VerFindFileA(DWORD uFlags, LPSTR szFileName, LPSTR szWinDir, LPSTR szAppDir,
                          LPSTR szCurDir, PUINT lpuCurDirLen, LPSTR szDestDir, PUINT lpuDestDirLen) {
    ensure_real_version();
    return g_fn_VerFindFileA
        ? g_fn_VerFindFileA(uFlags, szFileName, szWinDir, szAppDir, szCurDir, lpuCurDirLen, szDestDir, lpuDestDirLen)
        : 0;
}

DWORD WINAPI VerFindFileW(DWORD uFlags, LPWSTR szFileName, LPWSTR szWinDir, LPWSTR szAppDir,
                          LPWSTR szCurDir, PUINT lpuCurDirLen, LPWSTR szDestDir, PUINT lpuDestDirLen) {
    ensure_real_version();
    return g_fn_VerFindFileW
        ? g_fn_VerFindFileW(uFlags, szFileName, szWinDir, szAppDir, szCurDir, lpuCurDirLen, szDestDir, lpuDestDirLen)
        : 0;
}

DWORD WINAPI VerInstallFileA(DWORD uFlags, LPSTR szSrcFileName, LPSTR szDestFileName,
                             LPSTR szSrcDir, LPSTR szDestDir, LPSTR szCurDir,
                             LPSTR szTmpFile, PUINT lpuTmpFileLen) {
    ensure_real_version();
    return g_fn_VerInstallFileA
        ? g_fn_VerInstallFileA(uFlags, szSrcFileName, szDestFileName, szSrcDir, szDestDir, szCurDir, szTmpFile, lpuTmpFileLen)
        : 0;
}

DWORD WINAPI VerInstallFileW(DWORD uFlags, LPWSTR szSrcFileName, LPWSTR szDestFileName,
                             LPWSTR szSrcDir, LPWSTR szDestDir, LPWSTR szCurDir,
                             LPWSTR szTmpFile, PUINT lpuTmpFileLen) {
    ensure_real_version();
    return g_fn_VerInstallFileW
        ? g_fn_VerInstallFileW(uFlags, szSrcFileName, szDestFileName, szSrcDir, szDestDir, szCurDir, szTmpFile, lpuTmpFileLen)
        : 0;
}

DWORD WINAPI VerLanguageNameA(DWORD wLang, LPSTR szLang, DWORD cchLang) {
    ensure_real_version();
    return g_fn_VerLanguageNameA ? g_fn_VerLanguageNameA(wLang, szLang, cchLang) : 0;
}

DWORD WINAPI VerLanguageNameW(DWORD wLang, LPWSTR szLang, DWORD cchLang) {
    ensure_real_version();
    return g_fn_VerLanguageNameW ? g_fn_VerLanguageNameW(wLang, szLang, cchLang) : 0;
}

BOOL WINAPI VerQueryValueA(LPCVOID pBlock, LPCSTR lpSubBlock, LPVOID *lplpBuffer, PUINT puLen) {
    ensure_real_version();
    return g_fn_VerQueryValueA ? g_fn_VerQueryValueA(pBlock, lpSubBlock, lplpBuffer, puLen) : FALSE;
}

BOOL WINAPI VerQueryValueW(LPCVOID pBlock, LPCWSTR lpSubBlock, LPVOID *lplpBuffer, PUINT puLen) {
    ensure_real_version();
    return g_fn_VerQueryValueW ? g_fn_VerQueryValueW(pBlock, lpSubBlock, lplpBuffer, puLen) : FALSE;
}

/* ------------------------------------------------------------------------- */
/* Thread-local stash for DefWindowProc WM_MOUSE promotion                   */
/* ------------------------------------------------------------------------- */

static H18PendingMouse *get_tls_pending(void) {
    if (g_tls_pending == TLS_OUT_OF_INDEXES) return NULL;
    H18PendingMouse *p = (H18PendingMouse *)TlsGetValue(g_tls_pending);
    if (!p) {
        p = (H18PendingMouse *)HeapAlloc(GetProcessHeap(), HEAP_ZERO_MEMORY, sizeof(H18PendingMouse));
        if (p) TlsSetValue(g_tls_pending, p);
    }
    return p;
}

/* ------------------------------------------------------------------------- */
/* WH_GETMESSAGE hook: translate WM_MOUSE* -> WM_POINTER*                    */
/* ------------------------------------------------------------------------- */

static UINT32 buttons_to_pointer_flags(DWORD buttons) {
    UINT32 f = 0;
    if (buttons & MK_LBUTTON)  f |= POINTER_MESSAGE_FLAG_FIRSTBUTTON;
    if (buttons & MK_RBUTTON)  f |= POINTER_MESSAGE_FLAG_SECONDBUTTON;
    if (buttons & MK_MBUTTON)  f |= POINTER_MESSAGE_FLAG_THIRDBUTTON;
    if (buttons & MK_XBUTTON1) f |= POINTER_MESSAGE_FLAG_FOURTHBUTTON;
    if (buttons & MK_XBUTTON2) f |= POINTER_MESSAGE_FLAG_FIFTHBUTTON;
    return f;
}

static LRESULT CALLBACK getmsg_hook_proc(int nCode, WPARAM wParam, LPARAM lParam) {
    if (nCode == HC_ACTION && wParam == PM_REMOVE && g_mouse_in_pointer_enabled) {
        MSG *msg = (MSG *)lParam;
        if (msg && msg->hwnd) {
            UINT m = msg->message;
            BOOL is_mouse = FALSE;
            BOOL is_wheel = FALSE;
            BOOL is_down = FALSE;
            BOOL is_up = FALSE;
            DWORD toggle_btn = 0;
            INT32 change_type = H18_BTN_NONE;
            SHORT wheel_delta = 0;

            switch (m) {
                case WM_MOUSEMOVE:
                    is_mouse = TRUE;
                    break;
                case WM_LBUTTONDOWN:
                    is_mouse = TRUE; is_down = TRUE; toggle_btn = MK_LBUTTON; change_type = H18_BTN_FIRST_DOWN;
                    break;
                case WM_LBUTTONUP:
                    is_mouse = TRUE; is_up = TRUE; toggle_btn = MK_LBUTTON; change_type = H18_BTN_FIRST_UP;
                    break;
                case WM_RBUTTONDOWN:
                    is_mouse = TRUE; is_down = TRUE; toggle_btn = MK_RBUTTON; change_type = H18_BTN_SECOND_DOWN;
                    break;
                case WM_RBUTTONUP:
                    is_mouse = TRUE; is_up = TRUE; toggle_btn = MK_RBUTTON; change_type = H18_BTN_SECOND_UP;
                    break;
                case WM_MBUTTONDOWN:
                    is_mouse = TRUE; is_down = TRUE; toggle_btn = MK_MBUTTON; change_type = H18_BTN_THIRD_DOWN;
                    break;
                case WM_MBUTTONUP:
                    is_mouse = TRUE; is_up = TRUE; toggle_btn = MK_MBUTTON; change_type = H18_BTN_THIRD_UP;
                    break;
                case WM_XBUTTONDOWN:
                    is_mouse = TRUE; is_down = TRUE;
                    if (HIWORD(msg->wParam) == XBUTTON1) { toggle_btn = MK_XBUTTON1; change_type = H18_BTN_FOURTH_DOWN; }
                    else { toggle_btn = MK_XBUTTON2; change_type = H18_BTN_FIFTH_DOWN; }
                    break;
                case WM_XBUTTONUP:
                    is_mouse = TRUE; is_up = TRUE;
                    if (HIWORD(msg->wParam) == XBUTTON1) { toggle_btn = MK_XBUTTON1; change_type = H18_BTN_FOURTH_UP; }
                    else { toggle_btn = MK_XBUTTON2; change_type = H18_BTN_FIFTH_UP; }
                    break;
                case WM_MOUSEWHEEL:
                case WM_MOUSEHWHEEL:
                    is_mouse = TRUE; is_wheel = TRUE;
                    wheel_delta = (SHORT)HIWORD(msg->wParam);
                    break;
                default:
                    break;
            }

            if (is_mouse) {
                POINT pt;
                pt.x = (SHORT)LOWORD(msg->lParam);
                pt.y = (SHORT)HIWORD(msg->lParam);
                if (!is_wheel) {
                    ClientToScreen(msg->hwnd, &pt);
                }

                DWORD prev_buttons = g_buttons_mask;
                if (is_down) {
                    g_buttons_mask |= toggle_btn;
                } else if (is_up) {
                    g_buttons_mask &= ~toggle_btn;
                } else if (!is_wheel) {
                    /* Sync button state from WM_MOUSEMOVE wParam in case a button transitioned externally. */
                    DWORD wk = (DWORD)(msg->wParam & (MK_LBUTTON | MK_RBUTTON | MK_MBUTTON | MK_XBUTTON1 | MK_XBUTTON2));
                    g_buttons_mask = wk;
                }

                DWORD new_buttons = g_buttons_mask;
                UINT ptr_msg = WM_POINTERUPDATE;
                UINT32 info_flags = POINTER_MESSAGE_FLAG_INRANGE | POINTER_MESSAGE_FLAG_PRIMARY;
                UINT32 msg_flags = POINTER_MESSAGE_FLAG_INRANGE | POINTER_MESSAGE_FLAG_PRIMARY;

                if (is_wheel) {
                    ptr_msg = (m == WM_MOUSEWHEEL) ? WM_POINTERWHEEL : WM_POINTERHWHEEL;
                    info_flags |= (m == WM_MOUSEWHEEL) ? POINTER_FLAG_WHEEL : POINTER_FLAG_HWHEEL;
                    if (new_buttons) info_flags |= POINTER_MESSAGE_FLAG_INCONTACT;
                    info_flags |= buttons_to_pointer_flags(new_buttons);
                    msg_flags = (UINT32)(UINT16)wheel_delta;
                } else if (is_down) {
                    if (prev_buttons == 0) {
                        ptr_msg = WM_POINTERDOWN;
                        info_flags |= POINTER_FLAG_DOWN | POINTER_MESSAGE_FLAG_INCONTACT;
                        msg_flags |= POINTER_MESSAGE_FLAG_INCONTACT;
                    } else {
                        ptr_msg = WM_POINTERUPDATE;
                        info_flags |= POINTER_FLAG_UPDATE | POINTER_MESSAGE_FLAG_INCONTACT;
                        msg_flags |= POINTER_MESSAGE_FLAG_INCONTACT;
                    }
                    info_flags |= buttons_to_pointer_flags(new_buttons);
                    msg_flags |= buttons_to_pointer_flags(new_buttons);
                } else if (is_up) {
                    if (new_buttons == 0) {
                        ptr_msg = WM_POINTERUP;
                        info_flags |= POINTER_FLAG_UP;
                    } else {
                        ptr_msg = WM_POINTERUPDATE;
                        info_flags |= POINTER_FLAG_UPDATE | POINTER_MESSAGE_FLAG_INCONTACT;
                        msg_flags |= POINTER_MESSAGE_FLAG_INCONTACT;
                        info_flags |= buttons_to_pointer_flags(new_buttons);
                        msg_flags |= buttons_to_pointer_flags(new_buttons);
                    }
                } else {
                    ptr_msg = WM_POINTERUPDATE;
                    info_flags |= POINTER_FLAG_UPDATE;
                    if (new_buttons) {
                        info_flags |= POINTER_MESSAGE_FLAG_INCONTACT;
                        msg_flags |= POINTER_MESSAGE_FLAG_INCONTACT;
                    }
                    info_flags |= buttons_to_pointer_flags(new_buttons);
                    msg_flags |= buttons_to_pointer_flags(new_buttons);
                }

                UINT32 frame = (UINT32)InterlockedIncrement(&g_frame_id);
                LARGE_INTEGER qpc;
                qpc.QuadPart = 0;
                QueryPerformanceCounter(&qpc);

                POINT pt_him;
                pt_him.x = MulDiv(pt.x, 2540, (int)g_cached_dpi_x);
                pt_him.y = MulDiv(pt.y, 2540, (int)g_cached_dpi_y);

                DWORD key_states = (DWORD)(msg->wParam & (MK_CONTROL | MK_SHIFT | MK_LBUTTON | MK_RBUTTON | MK_MBUTTON | MK_XBUTTON1 | MK_XBUTTON2));

                if (g_lock_ready) EnterCriticalSection(&g_lock);
                g_last_info.pointerType = H18_PT_MOUSE;
                g_last_info.pointerId = H18_MOUSE_POINTER_ID;
                g_last_info.frameId = frame;
                g_last_info.pointerFlags = info_flags;
                g_last_info.sourceDevice = NULL;
                g_last_info.hwndTarget = msg->hwnd;
                g_last_info.ptPixelLocation = pt;
                g_last_info.ptHimetricLocation = pt_him;
                g_last_info.ptPixelLocationRaw = pt;
                g_last_info.ptHimetricLocationRaw = pt_him;
                g_last_info.dwTime = msg->time ? msg->time : GetTickCount();
                g_last_info.historyCount = 1;
                g_last_info.InputData = is_wheel ? (INT32)wheel_delta : 0;
                g_last_info.dwKeyStates = key_states;
                g_last_info.PerformanceCount = (UINT64)qpc.QuadPart;
                g_last_info.ButtonChangeType = change_type;
                if (g_lock_ready) LeaveCriticalSection(&g_lock);

                WPARAM ptr_wparam = MAKEWPARAM((WORD)H18_MOUSE_POINTER_ID, (WORD)(msg_flags & 0xFFFFu));
                LPARAM ptr_lparam = MAKELPARAM((SHORT)pt.x, (SHORT)pt.y);

                /* Send WM_POINTERENTER once when entering a new window. */
                if (msg->hwnd != g_entered_hwnd) {
                    HWND prev_hwnd = g_entered_hwnd;
                    g_entered_hwnd = msg->hwnd;
                    if (prev_hwnd && IsWindow(prev_hwnd)) {
                        SendMessageW(prev_hwnd, WM_POINTERLEAVE,
                                     MAKEWPARAM((WORD)H18_MOUSE_POINTER_ID, (WORD)(POINTER_MESSAGE_FLAG_PRIMARY)),
                                     ptr_lparam);
                    }
                    WPARAM enter_wp = MAKEWPARAM((WORD)H18_MOUSE_POINTER_ID,
                                                 (WORD)(POINTER_MESSAGE_FLAG_NEW | POINTER_MESSAGE_FLAG_INRANGE | POINTER_MESSAGE_FLAG_PRIMARY));
                    SendMessageW(msg->hwnd, WM_POINTERENTER, enter_wp, ptr_lparam);
                }

                check_env_flags();
                if (g_dual_mode) {
                    SendMessageW(msg->hwnd, ptr_msg, ptr_wparam, ptr_lparam);
                } else {
                    if (is_down || is_up) {
                        shim_log("tx orig=0x%04x -> ptr=0x%04x hwnd=%p pt=(%ld,%ld) flags=0x%08lx btn=%d",
                                 m, ptr_msg, (void*)msg->hwnd, (long)pt.x, (long)pt.y,
                                 (unsigned long)info_flags, (int)change_type);
                    }
                    H18PendingMouse *pend = get_tls_pending();
                    if (pend) {
                        pend->active = TRUE;
                        pend->hwnd = msg->hwnd;
                        pend->ptrMsg = ptr_msg;
                        pend->origMsg = m;
                        pend->origWParam = msg->wParam;
                        pend->origLParam = msg->lParam;
                    }
                    msg->message = ptr_msg;
                    msg->wParam = ptr_wparam;
                    msg->lParam = ptr_lparam;
                }
            }
        }
    }
    return CallNextHookEx(NULL, nCode, wParam, lParam);
}

static void install_thread_hook(DWORD tid) {
    if (tid == 0) return;
    if (g_lock_ready) EnterCriticalSection(&g_lock);
    for (int i = 0; i < g_thread_hook_count; i++) {
        if (g_thread_hooks[i].tid == tid) {
            if (g_lock_ready) LeaveCriticalSection(&g_lock);
            return;
        }
    }
    if (g_thread_hook_count < MAX_THREAD_HOOKS) {
        HHOOK h = SetWindowsHookExW(WH_GETMESSAGE, getmsg_hook_proc, NULL, tid);
        if (h) {
            g_thread_hooks[g_thread_hook_count].tid = tid;
            g_thread_hooks[g_thread_hook_count].hHook = h;
            g_thread_hook_count++;
            shim_log("Installed WH_GETMESSAGE hook on tid=%lu hook=%p", (unsigned long)tid, (void*)h);
        } else {
            shim_log("ERROR: SetWindowsHookExW failed tid=%lu err=%lu", (unsigned long)tid, (unsigned long)GetLastError());
        }
    }
    if (g_lock_ready) LeaveCriticalSection(&g_lock);
}

static BOOL CALLBACK enum_windows_hook_cb(HWND hwnd, LPARAM lParam) {
    (void)lParam;
    DWORD pid = 0;
    DWORD tid = GetWindowThreadProcessId(hwnd, &pid);
    if (pid == GetCurrentProcessId() && tid != 0) {
        install_thread_hook(tid);
    }
    return TRUE;
}

/* ------------------------------------------------------------------------- */
/* Win8+ WM_POINTER API shim implementations                                 */
/* ------------------------------------------------------------------------- */

static BOOL WINAPI shim_EnableMouseInPointer(BOOL fEnable) {
    shim_log("EnableMouseInPointer(%d)", (int)(fEnable != FALSE));
    InterlockedExchange(&g_mouse_in_pointer_enabled, fEnable ? 1 : 0);

    if (fEnable) {
        HDC hdc = GetDC(NULL);
        if (hdc) {
            int dx = GetDeviceCaps(hdc, LOGPIXELSX);
            int dy = GetDeviceCaps(hdc, LOGPIXELSY);
            if (dx > 0) g_cached_dpi_x = (UINT)dx;
            if (dy > 0) g_cached_dpi_y = (UINT)dy;
            ReleaseDC(NULL, hdc);
        }
        install_thread_hook(GetCurrentThreadId());
        EnumWindows(enum_windows_hook_cb, 0);
    }

    SetLastError(ERROR_SUCCESS);
    return TRUE;
}

static BOOL WINAPI shim_IsMouseInPointerEnabled(void) {
    return g_mouse_in_pointer_enabled ? TRUE : FALSE;
}

static BOOL WINAPI shim_GetPointerType(UINT32 pointerId, UINT32 *pointerType) {
    if (!pointerType) {
        SetLastError(ERROR_INVALID_PARAMETER);
        return FALSE;
    }
    if (pointerId == H18_MOUSE_POINTER_ID) {
        *pointerType = H18_PT_MOUSE;
        SetLastError(ERROR_SUCCESS);
        return TRUE;
    }
    SetLastError(ERROR_INVALID_PARAMETER);
    return FALSE;
}

static BOOL copy_last_pointer_info(UINT32 pointerId, H18PointerInfo *out) {
    if (!out || pointerId != H18_MOUSE_POINTER_ID) {
        SetLastError(ERROR_INVALID_PARAMETER);
        return FALSE;
    }
    if (g_lock_ready) EnterCriticalSection(&g_lock);
    *out = g_last_info;
    if (g_lock_ready) LeaveCriticalSection(&g_lock);
    if (out->pointerId == 0) {
        out->pointerType = H18_PT_MOUSE;
        out->pointerId = H18_MOUSE_POINTER_ID;
        out->historyCount = 1;
    }
    SetLastError(ERROR_SUCCESS);
    return TRUE;
}

static BOOL WINAPI shim_GetPointerInfo(UINT32 pointerId, H18PointerInfo *pointerInfo) {
    return copy_last_pointer_info(pointerId, pointerInfo);
}

static BOOL WINAPI shim_GetPointerInfoHistory(UINT32 pointerId, UINT32 *entriesCount, H18PointerInfo *pointerInfo) {
    if (!entriesCount || pointerId != H18_MOUSE_POINTER_ID) {
        SetLastError(ERROR_INVALID_PARAMETER);
        return FALSE;
    }
    if (*entriesCount == 0 || !pointerInfo) {
        *entriesCount = 1;
        SetLastError(ERROR_SUCCESS);
        return TRUE;
    }
    *entriesCount = 1;
    return copy_last_pointer_info(pointerId, pointerInfo);
}

static BOOL WINAPI shim_GetPointerFrameInfo(UINT32 pointerId, UINT32 *pointerCount, H18PointerInfo *pointerInfo) {
    return shim_GetPointerInfoHistory(pointerId, pointerCount, pointerInfo);
}

static BOOL WINAPI shim_GetPointerFrameInfoHistory(UINT32 pointerId, UINT32 *entriesCount, UINT32 *pointerCount, H18PointerInfo *pointerInfo) {
    if (!entriesCount || !pointerCount || pointerId != H18_MOUSE_POINTER_ID) {
        SetLastError(ERROR_INVALID_PARAMETER);
        return FALSE;
    }
    if (*entriesCount == 0 || *pointerCount == 0 || !pointerInfo) {
        *entriesCount = 1;
        *pointerCount = 1;
        SetLastError(ERROR_SUCCESS);
        return TRUE;
    }
    *entriesCount = 1;
    *pointerCount = 1;
    return copy_last_pointer_info(pointerId, pointerInfo);
}

static BOOL WINAPI shim_GetPointerCursorId(UINT32 pointerId, UINT32 *cursorId) {
    if (!cursorId || pointerId != H18_MOUSE_POINTER_ID) {
        SetLastError(ERROR_INVALID_PARAMETER);
        return FALSE;
    }
    *cursorId = 0;
    SetLastError(ERROR_SUCCESS);
    return TRUE;
}

static BOOL WINAPI shim_SkipPointerFrameMessages(UINT32 pointerId) {
    (void)pointerId;
    SetLastError(ERROR_SUCCESS);
    return TRUE;
}

static BOOL WINAPI shim_GetPointerDevices(UINT32 *deviceCount, void *pointerDevices) {
    (void)pointerDevices;
    if (!deviceCount) {
        SetLastError(ERROR_INVALID_PARAMETER);
        return FALSE;
    }
    *deviceCount = 0;
    SetLastError(ERROR_SUCCESS);
    return TRUE;
}

static BOOL WINAPI shim_GetPointerTouchInfo(UINT32 pointerId, void *touchInfo) {
    (void)pointerId; (void)touchInfo;
    SetLastError(ERROR_INVALID_PARAMETER);
    return FALSE;
}

static BOOL WINAPI shim_GetPointerTouchInfoHistory(UINT32 pointerId, UINT32 *entriesCount, void *touchInfo) {
    (void)pointerId; (void)entriesCount; (void)touchInfo;
    SetLastError(ERROR_INVALID_PARAMETER);
    return FALSE;
}

static BOOL WINAPI shim_GetPointerPenInfo(UINT32 pointerId, void *penInfo) {
    (void)pointerId; (void)penInfo;
    SetLastError(ERROR_INVALID_PARAMETER);
    return FALSE;
}

static BOOL WINAPI shim_GetPointerPenInfoHistory(UINT32 pointerId, UINT32 *entriesCount, void *penInfo) {
    (void)pointerId; (void)entriesCount; (void)penInfo;
    SetLastError(ERROR_INVALID_PARAMETER);
    return FALSE;
}

static FARPROC lookup_pointer_shim(LPCSTR name) {
    if (!name || HIWORD(name) == 0) return NULL;
    if (lstrcmpA(name, "EnableMouseInPointer") == 0)       return (FARPROC)(void*)shim_EnableMouseInPointer;
    if (lstrcmpA(name, "IsMouseInPointerEnabled") == 0)    return (FARPROC)(void*)shim_IsMouseInPointerEnabled;
    if (lstrcmpA(name, "GetPointerType") == 0)             return (FARPROC)(void*)shim_GetPointerType;
    if (lstrcmpA(name, "GetPointerInfo") == 0)             return (FARPROC)(void*)shim_GetPointerInfo;
    if (lstrcmpA(name, "GetPointerInfoHistory") == 0)      return (FARPROC)(void*)shim_GetPointerInfoHistory;
    if (lstrcmpA(name, "GetPointerFrameInfo") == 0)        return (FARPROC)(void*)shim_GetPointerFrameInfo;
    if (lstrcmpA(name, "GetPointerFrameInfoHistory") == 0) return (FARPROC)(void*)shim_GetPointerFrameInfoHistory;
    if (lstrcmpA(name, "GetPointerCursorId") == 0)         return (FARPROC)(void*)shim_GetPointerCursorId;
    if (lstrcmpA(name, "SkipPointerFrameMessages") == 0)   return (FARPROC)(void*)shim_SkipPointerFrameMessages;
    if (lstrcmpA(name, "GetPointerDevices") == 0)          return (FARPROC)(void*)shim_GetPointerDevices;
    if (lstrcmpA(name, "GetPointerTouchInfo") == 0)        return (FARPROC)(void*)shim_GetPointerTouchInfo;
    if (lstrcmpA(name, "GetPointerTouchInfoHistory") == 0) return (FARPROC)(void*)shim_GetPointerTouchInfoHistory;
    if (lstrcmpA(name, "GetPointerPenInfo") == 0)          return (FARPROC)(void*)shim_GetPointerPenInfo;
    if (lstrcmpA(name, "GetPointerPenInfoHistory") == 0)   return (FARPROC)(void*)shim_GetPointerPenInfoHistory;
    return NULL;
}

/* ------------------------------------------------------------------------- */
/* DefWindowProc hooks: promote stashed WM_MOUSE* on unhandled WM_POINTER*   */
/* ------------------------------------------------------------------------- */

static BOOL try_promote_pending_mouse(HWND hwnd, UINT msg, WPARAM wParam, LRESULT *outRes) {
    if (!g_mouse_in_pointer_enabled) return FALSE;
    if (LOWORD(wParam) != H18_MOUSE_POINTER_ID) return FALSE;
    if (msg != WM_POINTERUPDATE && msg != WM_POINTERDOWN && msg != WM_POINTERUP &&
        msg != WM_POINTERWHEEL && msg != WM_POINTERHWHEEL) {
        return FALSE;
    }

    H18PendingMouse *pend = get_tls_pending();
    if (!pend || !pend->active || pend->hwnd != hwnd || pend->ptrMsg != msg) {
        return FALSE;
    }

    UINT orig_msg = pend->origMsg;
    WPARAM orig_wp = pend->origWParam;
    LPARAM orig_lp = pend->origLParam;
    pend->active = FALSE;

    if (IsWindowUnicode(hwnd)) {
        WNDPROC wp = (WNDPROC)GetWindowLongPtrW(hwnd, GWLP_WNDPROC);
        if (wp) {
            *outRes = CallWindowProcW(wp, hwnd, orig_msg, orig_wp, orig_lp);
            return TRUE;
        }
    } else {
        WNDPROC wp = (WNDPROC)GetWindowLongPtrA(hwnd, GWLP_WNDPROC);
        if (wp) {
            *outRes = CallWindowProcA(wp, hwnd, orig_msg, orig_wp, orig_lp);
            return TRUE;
        }
    }
    return FALSE;
}

static LRESULT WINAPI hook_DefWindowProcW(HWND hwnd, UINT msg, WPARAM wParam, LPARAM lParam) {
    LRESULT promoted = 0;
    if (try_promote_pending_mouse(hwnd, msg, wParam, &promoted)) return promoted;
    if (g_orig_DefWindowProcW) return g_orig_DefWindowProcW(hwnd, msg, wParam, lParam);
    return DefWindowProcW(hwnd, msg, wParam, lParam);
}

static LRESULT WINAPI hook_DefWindowProcA(HWND hwnd, UINT msg, WPARAM wParam, LPARAM lParam) {
    LRESULT promoted = 0;
    if (try_promote_pending_mouse(hwnd, msg, wParam, &promoted)) return promoted;
    if (g_orig_DefWindowProcA) return g_orig_DefWindowProcA(hwnd, msg, wParam, lParam);
    return DefWindowProcA(hwnd, msg, wParam, lParam);
}

/* ------------------------------------------------------------------------- */
/* Box64-safe PE IAT hooking                                                 */
/* ------------------------------------------------------------------------- */

static FARPROC WINAPI hook_GetProcAddress(HMODULE hMod, LPCSTR lpProcName) {
    if (hMod && lpProcName && HIWORD(lpProcName) != 0) {
        HMODULE u32 = GetModuleHandleW(L"user32.dll");
        if (u32 && hMod == u32) {
            FARPROC shim = lookup_pointer_shim(lpProcName);
            if (shim) {
                shim_log("GetProcAddress(user32, %s) -> shim", lpProcName);
                return shim;
            }
        }
    }
    return real_get_proc(hMod, lpProcName);
}

static BOOL ascii_starts_with_ci(const char *s, const char *prefix) {
    while (*prefix) {
        char a = *s++;
        char b = *prefix++;
        if (a >= 'A' && a <= 'Z') a = (char)(a + ('a' - 'A'));
        if (b >= 'A' && b <= 'Z') b = (char)(b + ('a' - 'A'));
        if (a != b) return FALSE;
    }
    return TRUE;
}

static void replace_iat_slot(void **slot, void *replacement, void **save_orig) {
    if (!slot || *slot == replacement) return;
    DWORD old_prot = 0;
    if (VirtualProtect(slot, sizeof(void *), PAGE_READWRITE, &old_prot)) {
        if (save_orig && !*save_orig) *save_orig = *slot;
        *slot = replacement;
        VirtualProtect(slot, sizeof(void *), old_prot, &old_prot);
    }
}

static void patch_module_iat(HMODULE mod) {
    if (!mod || mod == g_self_module) return;

    BYTE *base = (BYTE *)mod;
    IMAGE_DOS_HEADER *dos = (IMAGE_DOS_HEADER *)base;
    if (dos->e_magic != IMAGE_DOS_SIGNATURE) return;
    IMAGE_NT_HEADERS *nt = (IMAGE_NT_HEADERS *)(base + dos->e_lfanew);
    if (nt->Signature != IMAGE_NT_SIGNATURE) return;

    IMAGE_DATA_DIRECTORY dir = nt->OptionalHeader.DataDirectory[IMAGE_DIRECTORY_ENTRY_IMPORT];
    if (dir.VirtualAddress == 0 || dir.Size == 0) return;

    IMAGE_IMPORT_DESCRIPTOR *imp = (IMAGE_IMPORT_DESCRIPTOR *)(base + dir.VirtualAddress);
    int hooked_count = 0;

    for (; imp->Name != 0; imp++) {
        const char *dll_name = (const char *)(base + imp->Name);
        BOOL is_k32 = ascii_starts_with_ci(dll_name, "kernel32.dll") ||
                      ascii_starts_with_ci(dll_name, "kernelbase.dll") ||
                      ascii_starts_with_ci(dll_name, "api-ms-win-core-libraryloader-");
        BOOL is_u32 = ascii_starts_with_ci(dll_name, "user32.dll");
        if (!is_k32 && !is_u32) continue;

        IMAGE_THUNK_DATA *orig_thunk = imp->OriginalFirstThunk
            ? (IMAGE_THUNK_DATA *)(base + imp->OriginalFirstThunk)
            : (IMAGE_THUNK_DATA *)(base + imp->FirstThunk);
        IMAGE_THUNK_DATA *iat_thunk = (IMAGE_THUNK_DATA *)(base + imp->FirstThunk);

        for (; orig_thunk->u1.AddressOfData != 0; orig_thunk++, iat_thunk++) {
            if (IMAGE_SNAP_BY_ORDINAL(orig_thunk->u1.Ordinal)) continue;
            IMAGE_IMPORT_BY_NAME *ibn = (IMAGE_IMPORT_BY_NAME *)(base + orig_thunk->u1.AddressOfData);
            const char *fn_name = (const char *)ibn->Name;

            if (is_k32 && lstrcmpA(fn_name, "GetProcAddress") == 0) {
                void *save = (void*)g_orig_GetProcAddress;
                replace_iat_slot((void **)&iat_thunk->u1.Function, (void*)hook_GetProcAddress, &save);
                if (!g_orig_GetProcAddress) g_orig_GetProcAddress = (PFN_GetProcAddress)save;
                hooked_count++;
            } else if (is_u32) {
                if (lstrcmpA(fn_name, "DefWindowProcW") == 0) {
                    void *save = (void*)g_orig_DefWindowProcW;
                    replace_iat_slot((void **)&iat_thunk->u1.Function, (void*)hook_DefWindowProcW, &save);
                    if (!g_orig_DefWindowProcW) g_orig_DefWindowProcW = (PFN_DefWindowProcW)save;
                    hooked_count++;
                } else if (lstrcmpA(fn_name, "DefWindowProcA") == 0) {
                    void *save = (void*)g_orig_DefWindowProcA;
                    replace_iat_slot((void **)&iat_thunk->u1.Function, (void*)hook_DefWindowProcA, &save);
                    if (!g_orig_DefWindowProcA) g_orig_DefWindowProcA = (PFN_DefWindowProcA)save;
                    hooked_count++;
                } else {
                    FARPROC shim = lookup_pointer_shim(fn_name);
                    if (shim) {
                        replace_iat_slot((void **)&iat_thunk->u1.Function, (void*)shim, NULL);
                        hooked_count++;
                    }
                }
            }
        }
    }

    if (hooked_count > 0) {
        shim_log("Patched IAT of module %p (%d slots)", (void*)mod, hooked_count);
    }
}

static void try_patch_named_module(LPCWSTR name) {
    HMODULE mod = name ? GetModuleHandleW(name) : GetModuleHandleW(NULL);
    if (!mod || mod == g_self_module) return;

    if (g_lock_ready) EnterCriticalSection(&g_lock);
    for (int i = 0; i < g_patched_count; i++) {
        if (g_patched_modules[i] == mod) {
            if (g_lock_ready) LeaveCriticalSection(&g_lock);
            return;
        }
    }
    if (g_patched_count < MAX_PATCHED_MODULES) {
        g_patched_modules[g_patched_count++] = mod;
    }
    if (g_lock_ready) LeaveCriticalSection(&g_lock);

    patch_module_iat(mod);
}

static void install_iat_hooks_all(void) {
    try_patch_named_module(NULL);
    try_patch_named_module(L"UnityPlayer.dll");
    try_patch_named_module(L"GameAssembly.dll");
    try_patch_named_module(L"mono-2.0-bdwgc.dll");
}

/* ------------------------------------------------------------------------- */
/* DllMain                                                                   */
/* ------------------------------------------------------------------------- */

BOOL WINAPI DllMain(HINSTANCE hinstDLL, DWORD fdwReason, LPVOID lpvReserved) {
    (void)lpvReserved;
    if (fdwReason == DLL_PROCESS_ATTACH) {
        g_self_module = (HMODULE)hinstDLL;
        DisableThreadLibraryCalls(hinstDLL);
        InitializeCriticalSection(&g_lock);
        g_lock_ready = TRUE;
        g_tls_pending = TlsAlloc();
        /* Safe in DllMain: uses only GetModuleHandleW + VirtualProtect, no LoadLibrary. */
        install_iat_hooks_all();
    } else if (fdwReason == DLL_PROCESS_DETACH) {
        if (g_tls_pending != TLS_OUT_OF_INDEXES) {
            TlsFree(g_tls_pending);
            g_tls_pending = TLS_OUT_OF_INDEXES;
        }
        if (g_lock_ready) {
            DeleteCriticalSection(&g_lock);
            g_lock_ready = FALSE;
        }
    }
    return TRUE;
}
