# 0017. Put each system's HTTP library behind one interface that keeps no state

Date of decision: 2026-12-29

## Context

BloodTV downloads with NSURLSession, libcurl or WinHTTP. A transfer has to be cancelled when the channel changes. The README promises no cookies and no disk cache. An idle connection left open can count as a second viewer on an IPTV account.

## Decision

Give all three the same results and errors. On Linux and Windows, a small C file exposes the same functions, and Blood drives the transfer in short steps, checking for cancellation between them. No Blood code runs inside a library callback. Keep no cookies or cache on any system.

Rationale unknown for keeping Blood code out of callbacks.

## Status

Accepted. macOS had the no-cookie, no-cache rule from the start.

## Consequences

- One Blood file serves both Linux and Windows.
- A new option has to be added in three places. Byte ranges needed that in `24cee5a`.
- BloodTV sends a browser-like User-Agent on Linux and Windows when none is given, because some panels refuse requests without one.

## Based on

Files: `sources/session.blood`, `sources/curl.blood`, `sources/curl_shim.c`, `sources/winhttp_shim.c`, `README.md`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `2c43261` feat(sources): libcurl networking on Linux
- `14056fb` fix(linux): review fixes for playback state, headers and packaging
- `3fc1f49` feat(windows): run BloodTV on Windows 10 and 11
- `24cee5a` fix: play plain-HTTP MP4 films on macOS
