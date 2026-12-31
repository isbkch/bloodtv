# Android TV: reconnects, mini-guide and local playlists

**Why:** the last open parts of the v0.6.0 roadmap's playback and Android items. A dropped live stream needs someone
to press Retry, there is no channel list over the picture, and a playlist can only come from a web address.

## What it does

- **Reconnect.** A live channel reconnects after an error or an unexpected end, waiting 0.6, 1.2, 2.4 (four times),
  then 10 s, as `Retry` does in `relay/relay.blood`. Three connections in a row that never played end it with the
  error. Films, and channels in a format the device can't play, show their error at once. Leaving or changing channel
  cancels a waiting reconnect. One connection at a time: many accounts allow no more.
- **Mini-guide.** A "Channels" button in the player's controls opens a panel over the picture, on the side where a line
  ends. So does the arrow toward that side while the controls are hidden, and the Guide key where the system passes it
  on: Google's Android TV keeps it for its own guide. It holds the list that previous/next moves through, starting at the current
  channel. OK plays a channel and closes the panel, as on the Mac. Back closes only the panel.
- **Local playlists.** "Choose a file" in the add dialog opens an installed file manager. A file manager can also open
  an `.m3u` with BloodTV, and the dialog says so where there is none. Google's Android TV 14 image has only a photo picker and stubs. The app keeps its own copy, so the drive can be removed, and choosing the same file again
  updates it. Backups leave these playlists out, because the file isn't on the other device.
- **Tests.** Plain JUnit in CI; UI and playback tests on an arm64 emulator with `scripts/test_android`.

## Approaches

- **Local files:** the system picker with "Open with" (chosen) needs no permission, but some TVs have no picker. Our
  own USB browser would work there, but needs access to all files and far more code.
- **UI tests in CI:** Blood compiles for `android-arm64` only and CI's emulators are x86_64, so CI only compiles them.

## Not included

Reconnecting films, searching inside the mini-guide, importing Xtream logins from files.
