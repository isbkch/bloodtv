# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

BloodTV is an IPTV player: a native macOS app (Apple Silicon, macOS 15+), a Windows x86_64 app (10 and 11) and a Linux x86_64 app, all written in [Blood](https://github.com/anomalyco/blood), and an Android TV app (Kotlin/Compose + Media3) that shares the Blood parsing core through a C-ABI library.

## Commands

Blood is pinned to `0.0.29` in `workspace.blood` and lives in `~/.blood/bin` (add it to `PATH`). `blood guide` covers the language offline.

```sh
blood check                      # typecheck & ownership, whole workspace
blood lint
blood test                       # all tests
blood test relay                 # one package (or a file: relay/relay_tests.blood)
blood test -k "resolve_url"      # one test, by substring of its name
blood test --list

./scripts/coverage               # blood test + PGO coverage; fails under 90% function coverage
./scripts/bundle                 # build/BloodTV.app, ad-hoc signed (--dmg to package)
./scripts/build_android          # cross-compiles core_ffi, then builds the release APK into build/ (-dev.apk without the release key)
./scripts/test_android           # Android UI and playback tests on an arm64 emulator or device (CI only compiles them)
./scripts/setup_linux_deps       # Linux only (sudo): Clang >= 19, dev packages, mpv, wgpu-native v29
./scripts/bundle_linux           # Linux tarball + .deb into build/
./scripts/bundle_windows         # Windows only (Git Bash): portable zip into build/

# Render a UI page to PNG without opening a window
./build/BloodTV.app/Contents/MacOS/bloodtv look guide out.png [en|ar|tr]
# pages: guide tvguide player airplay dialog xtream epg float update about language sync series sections notice narrow
```

`build_android` needs the Android SDK 35, NDK 27, CMake 3.22.1 and JDK 21. On Linux, set `BLOOD_CC` to a Clang >= 19 when the system one is older. CI runs `blood check`, `scripts/coverage` and `scripts/bundle` on macOS; `setup_linux_deps`, `blood check`, `scripts/coverage` and `scripts/bundle_linux` on Linux; `blood check`, `blood test` and `scripts/bundle_windows` on Windows; and `scripts/build_android` on Linux. It also runs [Blood Scanner](https://github.com/hashgraph-online/blood-scanner), which fails on high findings (such as new `std.Unsafe` code) unless `.github/blood-scan-accepted.toml` lists them. On Windows, check the repo out with LF line endings (`core.autocrlf false`).

## Architecture

Packages, from the bottom up: `core` (pure logic, no capabilities or FFI) → `sources` (NSURLSession; libcurl on Linux, WinHTTP on Windows), `player` (AVPlayer; mpv on Linux, Media Foundation on Windows), `window` (AppKit; zenity/kdialog and XDG paths on Linux, Win32 on Windows) → `relay` → `app` → `program` (`main`). Each `package.blood` declares its capabilities and an allowlist of FFI symbols, so a new Objective-C selector or C function must be added there too.

### App state and effects

`app/` is a message/effect loop:

- `model.blood`: `App.hear(msg)` does the state transitions. It does no I/O; it pushes `Effect`s onto `a.pending`.
- `view.blood`: draws from `App` and emits `Msg`s.
- `run.blood`: `run_gui_with` starts the background tasks and calls `window_loop`, which drains worker results into `App` and executes the pending effects.

Fetching playlists, EPG, logos and updates happens in forked workers. Each has a job queue and an inbox, both `Shared<Mutex<Vec<…>>>`, polled by the loop. `Shared` and `Relay` values are linear: every `.share()` needs a matching release.

`run_gui_with` also accepts a scripted `Vec<Msg>` and a support-directory override, which is how the tests drive the whole loop headlessly.

State lives in `~/Library/Application Support/BloodTV` (Linux: `$XDG_DATA_HOME/BloodTV`, default `~/.local/share/BloodTV`; Windows: `%LOCALAPPDATA%\BloodTV`): `library.json` (sources, favorites, resume positions), `cache.db` (SQLite playlist and EPG cache, stale after 6 hours) and `logos/`.

### Playback path (macOS)

`Relay.prepare` picks the URL that AVPlayer opens:

- `https://` HLS, and MP4 films over HTTP or HTTPS, with no custom headers: played directly.
- MP4 films with a custom User-Agent or Referer: fetched by the relay in slices as AVPlayer asks for byte ranges (`relay/film.blood`), never held whole.
- Other HLS (plain HTTP, or custom User-Agent/Referer): proxied through the localhost relay, which rewrites playlist URLs.
- Everything else, including raw `.ts` and extensionless URLs: `run_pump` streams it into `core`'s `TsSegmenter`, served as live HLS.

Each channel change bumps `active_gen`, and work holding an older generation stops. This matters because many IPTV accounts allow only one connection, so any new upstream work must check the generation.

Video is an `AVPlayerLayer` view inserted below Blood's `UiMetalView` (`window/plane.blood`); the UI is drawn transparently on top.

### Playback path (Linux)

`Player` (`player/player.blood`) hides the platform. On Linux, `.PlayChannel` skips `Relay.prepare`: `MpvPlayer.open` connects to mpv's JSON IPC socket (starting `mpv --idle` through `setsid -f` the first time) and sends `loadfile … replace` with the channel's User-Agent and Referer, so a channel change reuses the running mpv. `StopPlayback` and app exit call `Player.quit`; closing mpv's window surfaces `Failed("mpv closed")`, which returns to the guide. Networking (`sources/`) runs on libcurl through `curl_shim.c`.

Dropping files on the window (`window/drop.blood`) works on macOS and Windows only: Blood's Linux window host turns drops away.

### Playback path (Windows)

Windows uses the relay like macOS does: `Relay.prepare` picks the URL, and `WinPlayer` (`player/win.blood`, `mf_shim.c`) hands it to Media Foundation's media engine. Film files (`.mp4`, `.mkv`, …) are opened directly, over plain HTTP too. The picture goes into a DirectComposition tree of its own under Blood's transparent UI, on the same window.

- Media Foundation shows only H.264 inside live MPEG-TS. `RelayStatus.video_codec` tells `run.blood` what the stream carries, so a channel in HEVC or MPEG-2 gets a message instead of a black picture. Films in HEVC need Microsoft's paid HEVC extension; the error dialog links to it.
- `winhttp_shim.c` offers the same `bloodtv_curl_*` functions as `curl_shim.c`, so `curl.blood` serves both systems.
- Blood's Windows toolkit draws every line from left to right and doesn't join Arabic letters. `app/visual.blood` puts the text in display order first, so give all on-screen text to `on_screen()`, `button()` or `wrapping()` in `view.blood`, never to `v.text` as it is. They change nothing on the other systems.
- Blood opens the floating window without a frame; `settle_float` (`win_shim.c`) places it and lets the mouse move and resize it.
- Not on Windows: subtitles, media keys, AirPlay and in-app updates.

### Keeping one system's code out of the others' builds

A build fails if a symbol marked `@target(os: …)` for another system is reachable. Every macOS-only entry point starts with `if !(std.os.target() is .MacOs) { … }`, and Windows-only ones do the same with `.Windows`, written inline: Blood does not prune the branch when the check sits in a helper function. Services for other systems (`Curl`, `LinuxShell`, `Mf`, `WinShell`) are provided next to their macOS counterparts in every `provide` list. From a Mac, `blood build bloodtv.main --release --target x86_64-pc-windows-msvc --emit ir -o /tmp/x.ll` shows whether the Windows build still has only Windows code in it.

`relay/sync.blood` is a separate server that is reachable on the LAN. It hands the library backup to Android TV using a pairing code and QR.

### Android

`core_ffi` exports stateless `bloodtv_*` functions that take bytes or JSON and return a malloc'd JSON string. Android does its own networking and playback; only parsing, EPG and search come from Blood. Adding or changing an export touches:

1. `core_ffi/ffi.blood` (the `*_json_str` function and its `@export` wrapper)
2. `android/app/src/main/cpp/bloodtv_jni.c` (calls go between `blood_thread_enter`/`blood_thread_leave`, and the result is released with `bloodtv_free`)
3. `NativeCore.kt` (the `external fun` and JSON decoding)

`bloodtv_core.h` and `jniLibs/` are generated by `scripts/build_android` and gitignored.

## Project rules

- The macOS app links only Apple system frameworks; CI fails on any other dylib. The Linux binary links only system libraries plus the bundled `libwgpu_native.so` (in `/usr/lib/bloodtv` for the `.deb`). `BloodTV.exe` imports only DLLs that ship with Windows, so not the Visual C++ runtime; `scripts/bundle_windows` fails otherwise.
- Shared IPTV logic (parsing, EPG, search) belongs in `core/`, exposed through `core_ffi/`, so both platforms get it.
- For each on-screen string, add a `Text` case in `app/text.blood` with English, Arabic and Turkish translations on macOS. On Android TV, add English (`values/`), Arabic (`values-ar/`), Turkish (`values-tr/`) and Polish (`values-pl/`) versions. Release lint fails if any translation is missing. The macOS local-network prompt is translated in `scripts/bundle`. Provider content is never translated.
- Arabic mirrors the layout. On macOS, wrap any text that can break onto a second line in `paragraph()`, or the toolkit clips it. Check new screens with `look <page> <out.png> ar`; `narrow` is the smallest window with long names.
- Coverage is measured by a separate harness, `tools/cov/main.blood`, not by the `*_tests.blood` files. New functions need a call there as well as a test.
- The version is hardcoded in several places. For a bump, run `git grep` for the old version; it appears in `scripts/`, `core_ffi/ffi.blood` and its test, `tools/cov/main.blood`, the Android Gradle and Kotlin files (also raise `versionCode`), and the README and its release badge.
- After publishing a GitHub release, run `scripts/update_tap <version>` to update the Homebrew cask in `isbkch/homebrew-tap`. It needs the release's macOS `.zip` and `SHA256SUMS.txt`.
- Published Android APKs are signed with the release key by `scripts/build_android` (see `docs/adr/0024-sign-android-releases-with-a-release-key.md`). Never publish a `-dev.apk`, commit the key or change `android/release-key.lineage`: installed copies would stop updating.
- The Android updater (`Updates.kt`) offers updates only to builds signed with the release key, whose certificate it names, as `scripts/build_android` does. It looks for the release file ending in `-android-tv-arm64.apk` (`core/update.blood`), so keep that name.
- The in-app updater on macOS (`app/update.blood`) accepts only builds matching the pinned bundle identifier and Developer ID team, so changing either breaks updates for installed copies.
