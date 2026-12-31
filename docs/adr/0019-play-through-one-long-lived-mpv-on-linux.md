# 0019. Play through one long-lived mpv process on Linux

Date of decision: 2026-12-29

## Context

mpv plays every kind of stream BloodTV handles and sends custom headers itself, so the relay isn't needed.

Rationale unknown for running mpv as a separate program instead of embedding its library.

## Decision

Start the user's installed mpv on the first play and control it over a private socket. A channel change tells the running mpv to load a new address; mpv exits when the user goes back to the guide. Leave the relay out of playback.

## Status

Accepted

## Consequences

- Changing channel starts no process and opens no second provider connection.
- mpv must be installed, and video sits in its own window without BloodTV's controls.
- mpv is handed addresses from playlists nobody has vetted. `59999ce` limits it to web and file addresses, turns off yt-dlp (which put the password on a command line) and keeps the socket out of `/tmp`.
- mpv stops when a provider hangs up, so the app has to notice and reopen the channel.

## Based on

Files: `player/mpv.blood`, `player/mpv_ipc.blood`, `player/player.blood`, `app/run.blood`, `README.md`

Commits:

- `4110758` feat(player): add pure mpv JSON IPC helpers for the Linux player
- `0ea1928` feat(player): play channels in one persistent mpv on Linux
- `14056fb` fix(linux): review fixes for playback state, headers and packaging
- `59999ce` Merge main into feat/linux, and fix what the review found
