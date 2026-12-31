# 0006. Put the video in a native layer under a transparent UI

Date of decision: 2026-12-27

## Context

Controls and the channel list are drawn over the moving picture. The README gives the aim: let the system composite the video, for little CPU and battery use.

## Decision

Don't draw video frames in Blood's UI. Place the system's own video surface below the UI in the same window, and draw the UI with a transparent background while something plays.

## Status

Accepted on macOS and Windows. Linux shows video in mpv's own window instead.

## Consequences

- The app reaches into window internals that Blood doesn't manage: the view order on macOS, and a second DirectComposition tree on Windows.
- Each window must know when to be transparent, including the floating one.
- Linux has no BloodTV controls over the video.

## Based on

Files: `window/plane.blood`, `player/mf_shim.c`, `app/model.blood`, `app/run.blood`, `README.md`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `3fc1f49` feat(windows): run BloodTV on Windows 10 and 11
- `0ea1928` feat(player): play channels in one persistent mpv on Linux
