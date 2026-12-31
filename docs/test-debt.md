# Test debt, 31 December 2026

What a test pass over the critical paths found, what it added, and what is left. Paths are ranked by what breaks for a user if the code is wrong.

The 97% from `scripts/coverage` can't rank them. It says that `tools/cov` called a function, not that a test checked the result ([ADR 0009](adr/0009-measure-coverage-with-a-separate-program.md)). Before this pass, 20 deliberate bugs in the code below, all applied at once, failed none of the existing `core` and `app` tests. They now fail 20 tests.

## Fixed

**An unreadable `library.json` was lost.** The app started with an empty library when the file didn't decode, and saved that over it on exit, so one wrong value cost every playlist, login, favorite and resume position. `open_library` (`app/run.blood`) now renames the file to `library.json.bad` (then `.bad2`, and so on) and tells the user. Android keeps its own library and was not checked for this.

## Bugs found, not fixed

Each needs a decision about behaviour, or touches how data is read.

1. **An expired Xtream account empties the screen without an error.** Providers answer `{"user_info":{"auth":0}}` with status 200. `fetch_xtream_source` returns no channels and no error, so the loop shows "Loaded 0 channels" over the cached list. The saved cache survives (tested). The M3U path already reports this case. The screen part comes from reading the loop, not from a run.
2. **A reply that isn't a guide replaces the guide on screen with an empty one.** It has the same cause, in `run_epg_fetcher`. The saved guide survives (tested). The screen part comes from reading the loop.
3. **The end of a very compressible gzipped guide is dropped.** `gunzip_if_needed` takes at most 4 MB out for each 64 KB in, and drains only once more at the end. A guide of 60,000 programmes that shrank 123 times loaded 45,416 of them, with no error. One that shrank 3 times loaded whole. Reproduced; the test is there, skipped.
4. **Films vanish from the cache when only the film list fails to load.** Series are kept in that case; films are not. From reading `fetch_xtream_source` and `save_playlist_cache`.

Smaller: `detect_lan_ipv4` (`relay/sync.blood`) takes any `172.*` address for a private one, though its comment says 172.16 to 172.31.

## Added

| Path | If it is wrong | Tests |
|---|---|---|
| Saved library, across whole sessions and versions | Every playlist, login and favorite is lost | `app/persistence_tests.blood`, `core/library_tests.blood` |
| Merging or replacing with a backup; resume positions | Import or TV sync damages the library | `core/library_tests.blood` |
| Xtream, M3U and series fetching over HTTP | No channels, or an error page saved over good ones | `app/fetch_tests.blood` |
| Guide fetching, gzip, now and next | An empty or wrong guide | `app/fetch_tests.blood`, `core/guide_tests.blood` |
| Which addresses an update may come from; release parsing | An update from somewhere else is downloaded | `app/fetch_tests.blood`, `core/provider_tests.blood` |
| Odd provider replies: null, numbers, not a list | One bad entry loses the playlist | `core/provider_tests.blood` |
| MPEG-TS cutting: any chunk size, damage, noise | Live channels stall, or the app stops | `core/ts_tests.blood` |
| The JSON fields `NativeCore.kt` reads and writes | The TV app is blank, without an error | `core_ffi/android_contract_tests.blood` |

## Still uncovered

1. **`BloodTvViewModel.kt`** (saved sources, backup merge, resume positions, which load wins). It holds all of an Android user's data and has no test. `ReconnectTest` is the only JVM test file. Testing this needs the storage and network parts split out, or Robolectric.
2. **`NativeCore.kt` decoding.** The Blood side is now pinned; the Kotlin side is not. It needs `org.json` as a test dependency, because Android's own is a stub in JVM tests.
3. **Everything macOS-only, in CI.** The macOS job is commented out, so NSURLSession, AVPlayer and the signed-app swap in `install_update` are tested only when someone runs the suite on a Mac. The Android emulator tests are also run by hand.
4. **`download_and_install` past its address check, and `run_updater`.** The address is a constant, so a test would have to contact GitHub.
5. **The relay's 503 for a live stream that never starts.** The user would see an endless spinner.
6. **`on_media_command`, `on_menu_command` and the backup file panels.** They need a person or a real window. Low risk.

## Flaky tests

The untouched suite ran eight times on a busy Mac. Six runs passed, one had 1 failure and one had 3:

| Test | Failure |
|---|---|
| `the pump reconnects after every drop, and gives up on a page that isn't a stream` | `2 != 4` drops within 8 s |
| `stream_url hands over a live stream's bytes as they arrive` | 15,151 ms, limit 2,000 |
| `fetch_url handles 200 OK with custom headers, …` | timed out after 30 s |
| `fetch_url asks for part of a file and says which part came` | timed out after 30 s |

**Cause: an application firewall, not the code.** `blood test` builds a new program each run, so a per-app firewall such as LuLu sees an unknown one and holds its connections until someone clicks Allow. Its log has a prompt for a 127.0.0.1 connection only in the two failing runs, and in those runs the networked tests of a package stalled together for 15 to 30 s. Load alone did not cause a failure in the other six, nor in a run with the new tests under much heavier load. No sign of order dependence or shared state: tests use their own ports and folders, and the new files also pass when run alone.

Decided:

- **Firewall.** The test programs are now allowed on the Mac where this happened. On another Mac with such a firewall, allow them or pause it before trusting a failure.
- **Wall-clock limits.** They stay as they are. The first two tests above, and `SyncServer answers the TV while another client sends nothing, and stops at once` (4,000, 3,000 and 700 ms), fail on any long enough stall, but the limits are the point of the tests.

Still to do:

1. **Servers that wait forever.** The fake servers in `sources/sources_tests.blood` block in `accept`. If the client gives up first, the test hangs until the 30 s limit instead of saying what failed. That is the likely reason for the two timeouts. `run_provider` in `app/fetch_tests.blood` shows a version that can't hang.
2. **A test that changed with the date.** `SQLite channel & EPG cache persists …` saves its cache as of 27 December 2026, 16:46 UTC. Since 22:46 that day the cache counts as stale, so the test no longer covers a start from a fresh cache, and it looks up `provider.example` and `epg.example` in DNS. It still passes. Use the current time instead.
