// Windows HTTP transfers for bloodtv.sources: the functions of curl_shim.c, on WinHTTP.
//
// WinHTTP runs asynchronously and reports each finished step from its own threads. The callback only
// notes the step and wakes the pump; every WinHTTP call is made by the thread that pumps. So one
// step is in flight at a time, and a slow reader slows the download instead of filling memory.
//
// Each transfer has its own session, as on macOS: no cookies, no disk cache, and no idle connection
// left open that an IPTV account would count as a second viewer.
#include <windows.h>
#include <winhttp.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#define CHUNK 65536
// One pump reads at most this much before Blood gets to look at `keep_going` again.
#define PUMP_BYTES (1024 * 1024)

enum { STEP_NONE, STEP_SENT, STEP_HEADERS, STEP_READY, STEP_READ, STEP_ERROR };

typedef struct {
    volatile LONG refs;     // the pump's, plus the request handle's until its last callback
    HANDLE wake;
    HINTERNET session;
    HINTERNET connect;
    HINTERNET request;
    wchar_t *user;          // from http://user:password@host, else NULL
    wchar_t *password;

    // Written by the callback before it publishes `step`.
    volatile LONG step;
    DWORD step_value;       // bytes ready, bytes read, or the error
    volatile LONG cert_flags;

    uint8_t *buf;
    uint64_t len;
    uint64_t cap;
    uint64_t max_bytes;     // 0 = unlimited (streaming drains as it goes)
    uint64_t received;
    uint64_t started_ms;
    uint64_t moved_ms;      // last progress
    uint64_t total_ms;
    uint64_t stall_ms;
    DWORD status;
    int tried_login;
    int done;
    DWORD result;           // 0, or a WinHTTP / Win32 error
    uint8_t chunk[CHUNK];   // WinHTTP writes here until the read completes or the handle is gone
} Transfer;

static void drop(Transfer *t) {
    if (InterlockedDecrement(&t->refs) != 0) return;
    if (t->wake) CloseHandle(t->wake);
    free(t->user);
    free(t->password);
    free(t->buf);
    free(t);
}

static void publish(Transfer *t, LONG step, DWORD value) {
    t->step_value = value;
    InterlockedExchange(&t->step, step);
    SetEvent(t->wake);
}

// WinHTTP reports every TLS problem as one error; the callback before it says which.
static DWORD tls_error(DWORD error, DWORD flags) {
    if (error != ERROR_WINHTTP_SECURE_FAILURE) return error;
    if (flags & WINHTTP_CALLBACK_STATUS_FLAG_CERT_REVOKED) return ERROR_WINHTTP_SECURE_CERT_REVOKED;
    if (flags & WINHTTP_CALLBACK_STATUS_FLAG_CERT_CN_INVALID) return ERROR_WINHTTP_SECURE_CERT_CN_INVALID;
    if (flags & WINHTTP_CALLBACK_STATUS_FLAG_CERT_DATE_INVALID) return ERROR_WINHTTP_SECURE_CERT_DATE_INVALID;
    if (flags & WINHTTP_CALLBACK_STATUS_FLAG_INVALID_CA) return ERROR_WINHTTP_SECURE_INVALID_CA;
    if (flags & WINHTTP_CALLBACK_STATUS_FLAG_INVALID_CERT) return ERROR_WINHTTP_SECURE_INVALID_CERT;
    return error;
}

static void CALLBACK on_step(HINTERNET handle, DWORD_PTR context, DWORD what, LPVOID info, DWORD info_len) {
    (void)handle;
    Transfer *t = (Transfer *)context;
    if (!t) return;  // the session and connection handles carry no context
    switch (what) {
    case WINHTTP_CALLBACK_STATUS_SENDREQUEST_COMPLETE:
        publish(t, STEP_SENT, 0);
        break;
    case WINHTTP_CALLBACK_STATUS_HEADERS_AVAILABLE:
        publish(t, STEP_HEADERS, 0);
        break;
    case WINHTTP_CALLBACK_STATUS_DATA_AVAILABLE:
        publish(t, STEP_READY, *(DWORD *)info);
        break;
    case WINHTTP_CALLBACK_STATUS_READ_COMPLETE:
        publish(t, STEP_READ, info_len);
        break;
    case WINHTTP_CALLBACK_STATUS_SECURE_FAILURE:
        InterlockedExchange(&t->cert_flags, (LONG)*(DWORD *)info);
        break;
    case WINHTTP_CALLBACK_STATUS_REQUEST_ERROR: {
        DWORD error = ((WINHTTP_ASYNC_RESULT *)info)->dwError;
        publish(t, STEP_ERROR, tls_error(error, (DWORD)t->cert_flags));
        break;
    }
    case WINHTTP_CALLBACK_STATUS_HANDLE_CLOSING:
        drop(t);
        break;
    default:
        break;
    }
}

// UTF-8 to UTF-16, leaving out control characters so a playlist can't add its own header lines.
static wchar_t *widen(const uint8_t *s, uint64_t n) {
    if (n > 1024 * 1024) return NULL;
    int need = n ? MultiByteToWideChar(CP_UTF8, 0, (const char *)s, (int)n, NULL, 0) : 0;
    wchar_t *out = (wchar_t *)malloc(((size_t)need + 1) * sizeof *out);
    if (!out) return NULL;
    if (need) MultiByteToWideChar(CP_UTF8, 0, (const char *)s, (int)n, out, need);
    int k = 0;
    for (int i = 0; i < need; i++) {
        if (out[i] >= 0x20 && out[i] != 0x7f) out[k++] = out[i];
    }
    out[k] = 0;
    return out;
}

static wchar_t *copy_wide(const wchar_t *s, DWORD n) {
    wchar_t *out = (wchar_t *)malloc(((size_t)n + 1) * sizeof *out);
    if (!out) return NULL;
    memcpy(out, s, n * sizeof *out);
    out[n] = 0;
    return out;
}

// Undoes %XX in a user name or password taken from an address (ASCII only; the rest stays as it is).
static void unescape(wchar_t *s) {
    wchar_t *to = s;
    for (; *s; s++) {
        int v = 0;
        int k = 1;
        for (; s[0] == L'%' && k <= 2; k++) {
            wchar_t c = s[k];
            int d = c >= L'0' && c <= L'9' ? c - L'0' : c >= L'a' && c <= L'f' ? c - L'a' + 10 : c >= L'A' && c <= L'F' ? c - L'A' + 10 : -1;
            if (d < 0) break;
            v = v * 16 + d;
        }
        if (k == 3 && v >= 0x20 && v < 0x7f) {
            *to++ = (wchar_t)v;
            s += 2;
        } else {
            *to++ = *s;
        }
    }
    *to = 0;
}

static int finish(Transfer *t, DWORD error) {
    t->done = 1;
    t->result = error;
    return 1;
}

static int send_request(Transfer *t) {
    return WinHttpSendRequest(t->request, WINHTTP_NO_ADDITIONAL_HEADERS, 0, WINHTTP_NO_REQUEST_DATA, 0, 0, (DWORD_PTR)t);
}

// Asks what has arrived before reading it: a read waits until its buffer is full, which would hold
// back a live stream.
static int await_data(Transfer *t) {
    return WinHttpQueryDataAvailable(t->request, NULL);
}

static int keep_chunk(Transfer *t, DWORD n) {
    t->received += n;
    if (t->max_bytes != 0 && t->received > t->max_bytes) {
        finish(t, ERROR_FILE_TOO_LARGE);
        return 0;
    }
    if (t->len + n > t->cap) {
        uint64_t want = t->cap ? t->cap * 2 : CHUNK;
        while (want < t->len + n) want *= 2;
        uint8_t *grown = (uint8_t *)realloc(t->buf, want);
        if (!grown) {
            finish(t, ERROR_NOT_ENOUGH_MEMORY);
            return 0;
        }
        t->buf = grown;
        t->cap = want;
    }
    memcpy(t->buf + t->len, t->chunk, n);
    t->len += n;
    return 1;
}

void bloodtv_curl_close(uint64_t h) {
    Transfer *t = (Transfer *)(uintptr_t)h;
    if (!t) return;
    HINTERNET connect = t->connect;
    HINTERNET session = t->session;
    // The request's last callback releases its share, perhaps before this returns.
    if (t->request) WinHttpCloseHandle(t->request);
    if (connect) WinHttpCloseHandle(connect);
    if (session) WinHttpCloseHandle(session);
    drop(t);
}

static int add_header(HINTERNET request, const wchar_t *name, const wchar_t *value) {
    size_t n = wcslen(name) + wcslen(value) + 1;
    wchar_t *line = (wchar_t *)malloc(n * sizeof *line);
    if (!line) return 0;
    wcscpy_s(line, n, name);
    wcscat_s(line, n, value);
    BOOL ok = WinHttpAddRequestHeaders(request, line, (DWORD)-1, WINHTTP_ADDREQ_FLAG_ADD);
    free(line);
    return ok;
}

static int open_request(Transfer *t, const wchar_t *url, const wchar_t *ua, const wchar_t *referrer, const wchar_t *range, uint64_t connect_ms) {
    URL_COMPONENTS at = { .dwStructSize = sizeof at };
    at.dwSchemeLength = at.dwHostNameLength = at.dwUrlPathLength = at.dwExtraInfoLength = (DWORD)-1;
    at.dwUserNameLength = at.dwPasswordLength = (DWORD)-1;
    if (!WinHttpCrackUrl(url, 0, 0, &at)) return 0;
    if (at.dwUserNameLength) {
        t->user = copy_wide(at.lpszUserName, at.dwUserNameLength);
        t->password = copy_wide(at.lpszPassword ? at.lpszPassword : L"", at.lpszPassword ? at.dwPasswordLength : 0);
        if (!t->user || !t->password) return 0;
        unescape(t->user);
        unescape(t->password);
    }

    t->session = WinHttpOpen(ua, WINHTTP_ACCESS_TYPE_AUTOMATIC_PROXY, WINHTTP_NO_PROXY_NAME, WINHTTP_NO_PROXY_BYPASS, WINHTTP_FLAG_ASYNC);
    if (!t->session) return 0;
    DWORD steps = WINHTTP_CALLBACK_FLAG_ALL_COMPLETIONS | WINHTTP_CALLBACK_FLAG_HANDLES | WINHTTP_CALLBACK_FLAG_SECURE_FAILURE;
    if (WinHttpSetStatusCallback(t->session, on_step, steps, 0) == WINHTTP_INVALID_STATUS_CALLBACK) return 0;

    wchar_t *host = copy_wide(at.lpszHostName, at.dwHostNameLength);
    // The path and the query sit next to each other in `url`; what follows a # stays here.
    DWORD path_len = at.dwUrlPathLength + at.dwExtraInfoLength;
    const wchar_t *path_at = at.dwUrlPathLength ? at.lpszUrlPath : at.lpszExtraInfo;
    wchar_t *path = copy_wide(path_at ? path_at : L"", path_at ? path_len : 0);
    if (!host || !path) {
        free(host);
        free(path);
        return 0;
    }
    path[wcscspn(path, L"#")] = 0;
    LPCWSTR any[] = { L"*/*", NULL };
    t->connect = WinHttpConnect(t->session, host, at.nPort, 0);
    HINTERNET request = !t->connect ? NULL : WinHttpOpenRequest(
        t->connect, L"GET", path, NULL, WINHTTP_NO_REFERER, any,
        at.nScheme == INTERNET_SCHEME_HTTPS ? WINHTTP_FLAG_SECURE : 0);
    free(host);
    free(path);
    if (!request) return 0;
    DWORD_PTR me = (DWORD_PTR)t;
    if (!WinHttpSetOption(request, WINHTTP_OPTION_CONTEXT_VALUE, &me, sizeof me)) {
        WinHttpCloseHandle(request);
        return 0;
    }
    InterlockedIncrement(&t->refs);
    t->request = request;

    DWORD off = WINHTTP_DISABLE_COOKIES;
    DWORD follow = WINHTTP_OPTION_REDIRECT_POLICY_ALWAYS;  // also from https to http, like curl
    DWORD unpack = WINHTTP_DECOMPRESSION_FLAG_ALL;
    int wait = connect_ms > 0 && connect_ms < 600000 ? (int)connect_ms : 60000;
    // No limit on receiving here: the pump watches the total time and stalls.
    if (!WinHttpSetOption(request, WINHTTP_OPTION_DISABLE_FEATURE, &off, sizeof off) ||
        !WinHttpSetOption(request, WINHTTP_OPTION_REDIRECT_POLICY, &follow, sizeof follow) ||
        // Offsets count the file's own bytes, not a compressed copy's.
        (!range[0] && !WinHttpSetOption(request, WINHTTP_OPTION_DECOMPRESSION, &unpack, sizeof unpack)) ||
        !WinHttpSetTimeouts(request, wait, wait, 0, 0)) return 0;

    if (referrer[0] && !add_header(request, L"Referer: ", referrer)) return 0;
    if (range[0] && !add_header(request, L"Range: bytes=", range)) return 0;
    return send_request(t);
}

// Starts a GET, of the bytes in `range` ("0-499") if it isn't empty. total_ms of 0 sets no overall limit. A transfer that receives nothing for stall_s
// seconds fails as a timeout (0 disables). Returns 0 on failure.
uint64_t bloodtv_curl_open(
    const uint8_t *url, uint64_t url_len,
    const uint8_t *ua, uint64_t ua_len,
    const uint8_t *referrer, uint64_t referrer_len,
    const uint8_t *range, uint64_t range_len,
    uint64_t connect_ms, uint64_t total_ms, uint64_t stall_s, uint64_t max_bytes
) {
    Transfer *t = (Transfer *)calloc(1, sizeof *t);
    if (!t) return 0;
    t->refs = 1;
    t->wake = CreateEventW(NULL, FALSE, FALSE, NULL);
    t->max_bytes = max_bytes;
    t->total_ms = total_ms;
    t->stall_ms = stall_s * 1000;
    t->started_ms = t->moved_ms = GetTickCount64();
    wchar_t *u = widen(url, url_len);
    wchar_t *a = widen(ua, ua_len);
    wchar_t *r = widen(referrer, referrer_len);
    wchar_t *part = widen(range, range_len);
    int ok = t->wake && u && a && r && part && open_request(t, u, a, r, part, connect_ms);
    free(u);
    free(a);
    free(r);
    free(part);
    if (!ok) {
        bloodtv_curl_close((uint64_t)(uintptr_t)t);
        return 0;
    }
    return (uint64_t)(uintptr_t)t;
}

// Takes the transfer one step on. Returns 0 once it has finished.
static int advance(Transfer *t, LONG step) {
    t->moved_ms = GetTickCount64();
    BOOL ok = TRUE;
    switch (step) {
    case STEP_SENT:
        ok = WinHttpReceiveResponse(t->request, NULL);
        break;
    case STEP_HEADERS: {
        DWORD code = 0;
        DWORD size = sizeof code;
        ok = WinHttpQueryHeaders(t->request, WINHTTP_QUERY_STATUS_CODE | WINHTTP_QUERY_FLAG_NUMBER, WINHTTP_HEADER_NAME_BY_INDEX, &code, &size, WINHTTP_NO_HEADER_INDEX);
        if (!ok) break;
        if (code == HTTP_STATUS_DENIED && t->user && !t->tried_login) {
            t->tried_login = 1;
            ok = WinHttpSetCredentials(t->request, WINHTTP_AUTH_TARGET_SERVER, WINHTTP_AUTH_SCHEME_BASIC, t->user, t->password, NULL) && send_request(t);
            break;
        }
        t->status = code;
        ok = await_data(t);
        break;
    }
    case STEP_READY:
        if (t->step_value == 0) return !finish(t, 0);
        ok = WinHttpReadData(t->request, t->chunk, t->step_value < CHUNK ? t->step_value : CHUNK, NULL);
        break;
    case STEP_READ:
        if (t->step_value == 0) return !finish(t, 0);
        if (!keep_chunk(t, t->step_value)) return 0;
        ok = await_data(t);
        break;
    case STEP_ERROR:
        return !finish(t, t->step_value ? t->step_value : ERROR_WINHTTP_INTERNAL_ERROR);
    default:
        break;
    }
    if (!ok) {
        DWORD error = GetLastError();
        return !finish(t, error ? error : ERROR_WINHTTP_INTERNAL_ERROR);
    }
    return 1;
}

// Runs the transfer for up to wait_ms. Returns 1 once finished (see bloodtv_curl_result), else 0.
uint64_t bloodtv_curl_pump(uint64_t h, uint64_t wait_ms) {
    Transfer *t = (Transfer *)(uintptr_t)h;
    if (!t || t->done) return 1;
    uint64_t before = t->received;
    int moved = 0;
    while (t->received - before < PUMP_BYTES) {
        LONG step = InterlockedExchange(&t->step, STEP_NONE);
        if (step != STEP_NONE) {
            moved = 1;
            if (!advance(t, step)) return 1;
            continue;
        }
        if (moved || WaitForSingleObject(t->wake, (DWORD)wait_ms) != WAIT_OBJECT_0) break;
    }
    uint64_t now = GetTickCount64();
    if ((t->total_ms && now - t->started_ms > t->total_ms) || (t->stall_ms && now - t->moved_ms > t->stall_ms)) {
        finish(t, ERROR_WINHTTP_TIMEOUT);
    }
    return (uint64_t)t->done;
}

// Error of a finished transfer: 0, a WinHTTP code (12xxx), or ERROR_FILE_TOO_LARGE (223) when max_bytes was passed.
uint64_t bloodtv_curl_result(uint64_t h) {
    Transfer *t = (Transfer *)(uintptr_t)h;
    return t ? t->result : ERROR_WINHTTP_INTERNAL_ERROR;
}

// HTTP status of the response after any redirects (0 before headers arrive).
uint64_t bloodtv_curl_status(uint64_t h) {
    Transfer *t = (Transfer *)(uintptr_t)h;
    return t ? t->status : 0;
}

// Bytes buffered and not yet taken.
uint64_t bloodtv_curl_pending(uint64_t h) {
    Transfer *t = (Transfer *)(uintptr_t)h;
    return t ? t->len : 0;
}

// Moves up to cap buffered bytes into dst; returns how many.
uint64_t bloodtv_curl_take(uint64_t h, uint8_t *dst, uint64_t cap) {
    Transfer *t = (Transfer *)(uintptr_t)h;
    if (!t || !dst || cap == 0) return 0;
    uint64_t n = t->len < cap ? t->len : cap;
    memcpy(dst, t->buf, n);
    memmove(t->buf, t->buf + n, t->len - n);
    t->len -= n;
    return n;
}

// Copies the address after redirects (which = 0), the content type (1) or Content-Range (2) into dst as UTF-8;
// returns its full length (copy is truncated to cap).
uint64_t bloodtv_curl_info(uint64_t h, uint64_t which, uint8_t *dst, uint64_t cap) {
    Transfer *t = (Transfer *)(uintptr_t)h;
    if (!t || !t->request) return 0;
    DWORD size = 0;
    DWORD header = which == 2 ? WINHTTP_QUERY_CONTENT_RANGE : WINHTTP_QUERY_CONTENT_TYPE;
    if (which == 0) WinHttpQueryOption(t->request, WINHTTP_OPTION_URL, NULL, &size);
    else WinHttpQueryHeaders(t->request, header, WINHTTP_HEADER_NAME_BY_INDEX, WINHTTP_NO_OUTPUT_BUFFER, &size, WINHTTP_NO_HEADER_INDEX);
    if (size == 0 || GetLastError() != ERROR_INSUFFICIENT_BUFFER) return 0;
    wchar_t *wide = (wchar_t *)calloc(1, (size_t)size + sizeof *wide);
    if (!wide) return 0;
    BOOL ok = which == 0
        ? WinHttpQueryOption(t->request, WINHTTP_OPTION_URL, wide, &size)
        : WinHttpQueryHeaders(t->request, header, WINHTTP_HEADER_NAME_BY_INDEX, wide, &size, WINHTTP_NO_HEADER_INDEX);
    uint64_t n = 0;
    if (ok && wide[0]) {
        int need = WideCharToMultiByte(CP_UTF8, 0, wide, -1, NULL, 0, NULL, NULL);
        char *text = need > 1 ? (char *)malloc((size_t)need) : NULL;
        if (text) {
            WideCharToMultiByte(CP_UTF8, 0, wide, -1, text, need, NULL, NULL);
            n = (uint64_t)need - 1;
            if (dst && cap) memcpy(dst, text, n < cap ? n : cap);
            free(text);
        }
    }
    free(wide);
    return n;
}
