# Drop playlist files Implementation Plan

**Goal:** Dropping `.m3u` / `.m3u8` files on the main window adds them, on macOS and Windows.

**Architecture:** `DropZone` in `bloodtv.window` collects dropped paths natively and the window loop polls it, like the
menu and the media keys. `App.hear` picks the playlists, and one effect, shared with + File, reads and adds them.

**Spec:** `docs/superpowers/specs/2026-12-31-drop-playlists-design.md`. Executed in one session, task by task.

## Global constraints

- Blood 0.0.28. macOS links only Apple frameworks; `BloodTV.exe` imports only DLLs that ship with Windows.
- New selectors and C functions go in the allowlist in `window/package.blood`.
- macOS-only and Windows-only code starts with an inline `std.os.target()` check.
- New text in English, Arabic and Turkish. New functions get a test and a call in `tools/cov/main.blood`.

## Review focus

- A file without channels, or a folder named `x.m3u`: nothing is added and the notice names it. Task 1.
- The test streams are selected when a file is added: it still shows. Task 1.
- Names with spaces, Arabic letters or a capital `.M3U`: added under the right name. Tasks 1 and 2.
- Two drops before the loop looks: neither is lost. Tasks 2 and 3.
- Clicks and video after the hook is in place: unchanged. Tasks 2 and 4.

### Task 1: choosing, reading and adding

Files: `app/model.blood`, `app/run.blood`, `app/text.blood`, `app/app_tests.blood`, `tools/cov/main.blood`.

- `is_playlist_file(path: str) -> bool`: ends in `.m3u` or `.m3u8`, in any case.
- `Msg.DropFiles(Vec<str>)` pushes `Effect.AddFiles(Vec<str>)` with the playlists, or says `Text.OnlyPlaylistFiles`.
- `.AddFiles` adds each readable file with channels, shows the last, and says `CannotReadPlaylist(path)` or
  `Text.NoChannelsInFile(name)` for the first one left out. `.OpenFilePanel` pushes `.AddFiles([path])`.
- [ ] Tests first: which names count; the messages; a headless run that adds two files, one twice, one empty and one
  missing, starting from the test streams.

### Task 2: macOS

Files: `window/drop.blood`, `window/package.blood`, `window/window_tests.blood`, `app/run.blood`, `tools/cov/main.blood`.

- `DropZone.open(host: u64) -> Option<DropZone>`, `DropZone.poll(z) -> Vec<str>`, `DropZone.close(z)`.
- Class `BloodTvDropView`, registered for `public.file-url`, below `UiMetalView`. `performDragOperation:` keeps the
  file URLs in the view's own memory until `poll`.
- [ ] Tests first: a drop with a stand-in sender and a private pasteboard gives its paths once, in order; two drops
  before a poll give both; the view is under the interface and `close` removes it.

### Task 3: Windows

Files: `window/win_shim.c`, `window/windows.blood`, `window/drop.blood`, `window/window_tests.blood`.

- `bloodtv_win_accept_drops(hwnd: u64)` and `bloodtv_win_dropped(dst, cap) -> u64`: paths as UTF-8, one per line, since
  a Windows name can't hold a line break.
- [ ] A test posts a real `WM_DROPFILES` to a hidden window. It runs in CI.

### Task 4: finish

- README, ADR 0026, CLAUDE.md, roadmap ("macOS and Windows").
- `blood check`, `blood lint`, `scripts/coverage`, `scripts/bundle`, and the Windows IR build.
- By hand on this Mac: drag files from Finder, then click, play and close.
