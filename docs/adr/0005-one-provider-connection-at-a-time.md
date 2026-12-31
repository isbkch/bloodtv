# 0005. Hold one provider connection, and cancel old work with a generation number

Date of decision: 2026-12-27

## Context

Many IPTV accounts allow a single connection. The README names HTTP 403 and 509 errors as the result of opening a second one while changing channel.

## Decision

Give each channel change on the relay a new generation number. Work that holds an older number stops, and requests for an older channel are refused before they reach the provider.

## Status

Accepted. `6884e58` extended it to stale HLS proxy requests.

## Consequences

- Any new code that contacts the provider for playback must check the generation.
- Other parts follow the same limit in their own way: mpv replaces its stream, Windows closes idle connections, and Android hangs up before it reconnects.

## Based on

Files: `relay/relay.blood`, `relay/hls.blood`, `relay/film.blood`, `sources/winhttp_shim.c`, `android/app/src/main/java/com/bloodtv/tv/Reconnect.kt`, `README.md`, `CLAUDE.md`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `6884e58` fix(sync): encrypt LAN sync, limit code guesses, and guard stale HLS requests
- `0ea1928` feat(player): play channels in one persistent mpv on Linux
- `3fc1f49` feat(windows): run BloodTV on Windows 10 and 11
- `9177429` feat: reconnect dropped live channels on Android TV
