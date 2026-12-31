# Architecture decision records

Each record describes one choice that isn't obvious from the code. They were written on 2026-12-31, after the fact, from
the code and commit history at `f5ffc3e`.

- The reasons come from code comments, commit messages and documents in this repo. Where those give no reason, the record
  says "rationale unknown". If you know the reason, please fill it in.
- "Date of decision" is the date of the first commit that made the choice.
- When a decision changes, add a new record and mark the old one as superseded.

| | Decision | Date |
| :--- | :--- | :--- |
| [0001](0001-write-the-apps-in-blood.md) | Write the desktop apps and the shared core in Blood, pinned to one version | 2026-12-27 |
| [0002](0002-use-the-system-media-and-network-libraries.md) | Use the operating system's media and network libraries, and bundle no codecs | 2026-12-27 |
| [0003](0003-turn-raw-mpeg-ts-into-live-hls.md) | Turn raw MPEG-TS channels into live HLS on the user's machine | 2026-12-27 |
| [0004](0004-relay-only-what-the-player-cannot-open.md) | Relay a stream only when the player can't open it itself | 2026-12-27 |
| [0005](0005-one-provider-connection-at-a-time.md) | Hold one provider connection, and cancel old work with a generation number | 2026-12-27 |
| [0006](0006-put-video-in-a-native-layer-under-the-ui.md) | Put the video in a native layer under a transparent UI | 2026-12-27 |
| [0007](0007-message-and-effect-loop-with-polled-workers.md) | Run the app as a message and effect loop with polled workers | 2026-12-27 |
| [0008](0008-identify-channels-by-stream-url.md) | Identify channels by their stream URL | 2026-12-27 |
| [0009](0009-measure-coverage-with-a-separate-program.md) | Measure coverage with a separate program and require 90% | 2026-12-27 |
| [0010](0010-share-only-the-pure-core-with-android.md) | Share only the pure core with Android TV, through a stateless C interface | 2026-12-27 |
| [0011](0011-sign-android-releases-with-the-debug-key.md) | Sign Android releases with the debug key | 2026-12-27 |
| [0012](0012-cache-playlists-and-guides-as-packed-blocks.md) | Cache playlists and guides in SQLite as packed blocks, not rows | 2026-12-28 |
| [0013](0013-self-update-on-macos-only.md) | Update in place on macOS only, trusting Apple's signature | 2026-12-28 |
| [0014](0014-allow-plain-http-streams.md) | Allow plain HTTP to any host | 2026-12-27 |
| [0015](0015-encrypt-lan-sync-with-the-pairing-code.md) | Encrypt LAN sync with the pairing code, and refuse older clients | 2026-12-28 |
| [0016](0016-one-codebase-with-inline-platform-checks.md) | Keep one desktop codebase, with platform checks written inline | 2026-12-29 |
| [0017](0017-one-pumped-http-interface-that-keeps-no-state.md) | Put each system's HTTP library behind one interface that keeps no state | 2026-12-29 |
| [0018](0018-open-the-relay-to-the-lan-for-airplay-only.md) | Open the relay to the local network on macOS, for AirPlay only | 2026-12-29 |
| [0019](0019-play-through-one-long-lived-mpv-on-linux.md) | Play through one long-lived mpv process on Linux | 2026-12-29 |
| [0020](0020-each-app-has-its-own-translations.md) | Keep separate translations in each app, and fail the build on gaps | 2026-12-29 |
| [0021](0021-order-arabic-text-in-the-app-on-windows.md) | Put Arabic text in display order inside the app on Windows | 2026-12-29 |
| [0022](0022-limit-reconnects-by-failures-in-a-row.md) | Limit reconnects by failures in a row, not in total | 2026-12-31 |
| [0023](0023-copy-local-playlists-on-android.md) | Import local playlists on Android with the system picker, and keep a copy | 2026-12-31 |
| [0024](0024-sign-android-releases-with-a-release-key.md) | Sign Android releases with a release key that the debug key approved | 2026-12-31 |
| [0025](0025-update-in-place-on-android.md) | Update in place on Android TV through Android's installer | 2026-12-31 |
| [0026](0026-take-dropped-files-with-a-hook-on-each-system.md) | Take dropped files with a small hook on each system | 2026-12-31 |
