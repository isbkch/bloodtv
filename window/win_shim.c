// Windows desktop helpers for bloodtv.window: the system's file dialogs, its languages, and opening
// a link in the default app. Text crosses as UTF-8.
#ifndef UNICODE
#define UNICODE
#endif
#include <windows.h>
#include <commdlg.h>
#include <objbase.h>
#include <shellapi.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#define PATH_CHARS 32768

static wchar_t *wide(const uint8_t *s, uint64_t n) {
    if (n > 65535) return NULL;
    int len = n ? MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS, (const char *)s, (int)n, NULL, 0) : 0;
    if (n && len == 0) return NULL;
    wchar_t *out = (wchar_t *)calloc((size_t)len + 1, sizeof *out);
    if (out && len) MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS, (const char *)s, (int)n, out, len);
    return out;
}

// Writes `s` as UTF-8 when it fits; returns its full length either way.
static uint64_t put(const wchar_t *s, uint8_t *dst, uint64_t cap) {
    int chars = (int)wcslen(s);
    int need = chars ? WideCharToMultiByte(CP_UTF8, 0, s, chars, NULL, 0, NULL, NULL) : 0;
    if (need <= 0) return 0;
    if (dst && cap >= (uint64_t)need) WideCharToMultiByte(CP_UTF8, 0, s, chars, (char *)dst, need, NULL, NULL);
    return (uint64_t)need;
}

// Asks for a file: kind 0 a playlist to open, 1 a backup to open, 2 where to save a backup.
// Returns the length of the chosen path in dst, or 0 when the user cancels.
uint64_t bloodtv_win_pick(uint32_t kind, const uint8_t *title, uint64_t title_len, uint8_t *dst, uint64_t cap) {
    wchar_t *caption = wide(title, title_len);
    wchar_t *path = (wchar_t *)calloc(PATH_CHARS, sizeof *path);
    uint64_t n = 0;
    if (caption && path) {
        OPENFILENAMEW ask = { .lStructSize = sizeof ask };
        ask.hwndOwner = GetActiveWindow();
        ask.lpstrTitle = caption;
        ask.lpstrFile = path;
        ask.nMaxFile = PATH_CHARS;
        ask.lpstrFilter = kind == 0 ? L"M3U (*.m3u, *.m3u8)\0*.m3u;*.m3u8\0*.*\0*.*\0" : L"JSON (*.json)\0*.json\0*.*\0*.*\0";
        ask.Flags = OFN_EXPLORER | OFN_NOCHANGEDIR | OFN_HIDEREADONLY;
        BOOL chosen;
        if (kind == 2) {
            wcscpy_s(path, PATH_CHARS, L"bloodtv-backup.json");
            ask.lpstrDefExt = L"json";
            ask.Flags |= OFN_OVERWRITEPROMPT | OFN_PATHMUSTEXIST;
            chosen = GetSaveFileNameW(&ask);
        } else {
            ask.Flags |= OFN_FILEMUSTEXIST;
            chosen = GetOpenFileNameW(&ask);
        }
        if (chosen) n = put(path, dst, cap);
        if (n > cap) n = 0;
    }
    free(caption);
    free(path);
    return n;
}

// The user's Windows languages, most preferred first, as `ar-EG;en-US`; returns the full length.
uint64_t bloodtv_win_languages(uint8_t *dst, uint64_t cap) {
    ULONG count = 0;
    ULONG chars = 0;
    if (!GetUserPreferredUILanguages(MUI_LANGUAGE_NAME, &count, NULL, &chars) || chars < 2) return 0;
    wchar_t *list = (wchar_t *)calloc(chars, sizeof *list);
    if (!list) return 0;
    uint64_t n = 0;
    if (GetUserPreferredUILanguages(MUI_LANGUAGE_NAME, &count, list, &chars)) {
        // Each name ends in a zero, and the list in another one.
        for (ULONG i = 0; i + 1 < chars; i++) {
            if (list[i] == 0 && list[i + 1] != 0) list[i] = L';';
        }
        n = put(list, dst, cap);
    }
    free(list);
    return n;
}

// Opens a link in the app the user chose for it. Returns 1 once Windows has accepted it.
uint32_t bloodtv_win_open(const uint8_t *target, uint64_t len) {
    wchar_t *link = wide(target, len);
    if (!link) return 0;
    HRESULT com = CoInitializeEx(NULL, COINIT_APARTMENTTHREADED | COINIT_DISABLE_OLE1DDE);
    INT_PTR done = (INT_PTR)ShellExecuteW(NULL, L"open", link, NULL, NULL, SW_SHOWNORMAL);
    if (SUCCEEDED(com)) CoUninitialize();
    free(link);
    return done > 32;
}

// Hides the pointer; Windows shows it again by itself on the next mouse move.
void bloodtv_win_hide_cursor(void) { SetCursor(NULL); }

// --- Files dropped on the window ------------------------------------------------------------------

static WNDPROC proc_before_drops;
static uint8_t *dropped; // UTF-8 paths, each followed by a line break, which no Windows path can hold
static uint64_t dropped_len;

static void keep_path(const wchar_t *path) {
    uint64_t n = put(path, NULL, 0);
    uint8_t *more = n ? (uint8_t *)realloc(dropped, (size_t)(dropped_len + n + 1)) : NULL;
    if (!more) return;
    dropped = more;
    put(path, dropped + dropped_len, n);
    dropped_len += n;
    dropped[dropped_len++] = '\n';
}

static LRESULT CALLBACK drop_proc(HWND w, UINT msg, WPARAM wp, LPARAM lp) {
    if (msg != WM_DROPFILES) return CallWindowProcW(proc_before_drops, w, msg, wp, lp);
    HDROP drop = (HDROP)wp;
    UINT count = DragQueryFileW(drop, 0xFFFFFFFF, NULL, 0);
    for (UINT i = 0; i < count; i++) {
        UINT chars = DragQueryFileW(drop, i, NULL, 0);
        wchar_t *path = (wchar_t *)calloc((size_t)chars + 1, sizeof *path);
        if (path && DragQueryFileW(drop, i, path, chars + 1)) keep_path(path);
        free(path);
    }
    DragFinish(drop);
    return 0;
}

// Lets files be dropped on window `hwnd`: one window, the main one.
void bloodtv_win_accept_drops(uint64_t hwnd) {
    HWND w = (HWND)(uintptr_t)hwnd;
    WNDPROC proc = (WNDPROC)GetWindowLongPtrW(w, GWLP_WNDPROC);
    if (!proc || proc == drop_proc) return;
    proc_before_drops = proc;
    SetWindowLongPtrW(w, GWLP_WNDPROC, (LONG_PTR)drop_proc);
    DragAcceptFiles(w, TRUE);
}

// The paths dropped so far, one on each line. Returns their length; once they fit in dst they are forgotten.
uint64_t bloodtv_win_dropped(uint8_t *dst, uint64_t cap) {
    uint64_t n = dropped_len;
    if (n == 0 || cap < n) return n;
    memcpy(dst, dropped, (size_t)n);
    free(dropped);
    dropped = NULL;
    dropped_len = 0;
    return n;
}

// --- The floating window -------------------------------------------------------------------------

#define FLOAT_GAP 16      // from the edges of the screen
#define FLOAT_EDGE 6      // how close to its edge the mouse resizes it
#define FLOAT_CONTROLS 56 // the row of buttons at the bottom

static WNDPROC toolkit_proc;

// Tells Windows that the picture is a title bar to drag and the edges are a frame to resize.
static LRESULT CALLBACK float_proc(HWND w, UINT msg, WPARAM wp, LPARAM lp) {
    if (msg == WM_NCLBUTTONDBLCLK) return 0;
    LRESULT hit = CallWindowProcW(toolkit_proc, w, msg, wp, lp);
    if (msg != WM_NCHITTEST || hit != HTCLIENT) return hit;
    RECT r;
    if (!GetWindowRect(w, &r)) return hit;
    int dpi = (int)GetDpiForWindow(w);
    int edge = MulDiv(FLOAT_EDGE, dpi, 96);
    int x = (short)LOWORD(lp), y = (short)HIWORD(lp);
    BOOL left = x < r.left + edge, right = x >= r.right - edge;
    if (y < r.top + edge) return left ? HTTOPLEFT : right ? HTTOPRIGHT : HTTOP;
    if (y >= r.bottom - edge) return left ? HTBOTTOMLEFT : right ? HTBOTTOMRIGHT : HTBOTTOM;
    if (left) return HTLEFT;
    if (right) return HTRIGHT;
    return y < r.bottom - MulDiv(FLOAT_CONTROLS, dpi, 96) ? HTCAPTION : hit;
}

// Places the floating window in the bottom right corner of the screen that window `over` is on.
void bloodtv_win_settle_float(uint64_t over, uint64_t hwnd) {
    HWND w = (HWND)(uintptr_t)hwnd;
    HWND near_to = over ? (HWND)(uintptr_t)over : w;
    MONITORINFO screen = { .cbSize = sizeof screen };
    RECT r;
    int from = (int)GetDpiForWindow(w), to = (int)GetDpiForWindow(near_to);
    if (from && to && GetWindowRect(w, &r) && GetMonitorInfoW(MonitorFromWindow(near_to, MONITOR_DEFAULTTONEAREST), &screen)) {
        // The window takes on the other screen's scale when it gets there.
        int gap = MulDiv(FLOAT_GAP, to, 96);
        int x = screen.rcWork.right - MulDiv(r.right - r.left, to, from) - gap;
        int y = screen.rcWork.bottom - MulDiv(r.bottom - r.top, to, from) - gap;
        SetWindowPos(w, NULL, x, y, 0, 0, SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE);
    }
    WNDPROC proc = (WNDPROC)GetWindowLongPtrW(w, GWLP_WNDPROC);
    if (!proc || proc == float_proc) return;
    toolkit_proc = proc;
    SetWindowLongPtrW(w, GWLP_WNDPROC, (LONG_PTR)float_proc);
}
