# 0023. Import local playlists on Android with the system picker, and keep a copy

Date of decision: 2026-12-31

## Context

Users want to add a playlist from a USB drive. The drive gets unplugged, and Android's access to a chosen file ends. A file browser inside BloodTV would need access to all files and far more code.

## Decision

Let the user pick a file through an installed file manager, or open it from one with BloodTV. Store a copy in the app and read only that.

## Status

Accepted

## Consequences

- No storage permission is needed.
- Some TVs have no usable picker, so the dialog says to open the file from a file manager instead.
- Edits to the original don't show up until the user chooses the file again.
- Backups leave these playlists out, because the file isn't on the other device.
- Unused copies have to be cleaned up at launch.

## Based on

Files: `docs/superpowers/specs/2026-12-31-android-player-design.md`, `android/app/src/main/java/com/bloodtv/tv/LocalPlaylists.kt`, `android/app/src/main/java/com/bloodtv/tv/BloodTvViewModel.kt`, `android/app/src/main/AndroidManifest.xml`

Commits:

- `92a13fd` feat: add playlists from local files on Android TV
- `5cf1561` fix: don't leave unused playlist copies on Android TV
- `1dc0872` fix: offer BloodTV for more playlist file names on Android TV
