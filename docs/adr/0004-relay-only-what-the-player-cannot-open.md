# 0004. Relay a stream only when the player can't open it itself

Date of decision: 2026-12-27

## Context

Some providers require a custom User-Agent or Referer, which AVPlayer can't send. Other streams play as they are.

## Decision

Choose the route per channel:

- HTTPS HLS and MP4 films without custom headers go straight to the player.
- HLS that needs headers, and all plain-HTTP HLS, goes through the local proxy, which rewrites the addresses inside playlists.
- MP4 films that need headers are fetched by the relay in slices, so no film is held whole.
- Everything else is treated as raw MPEG-TS ([0003](0003-turn-raw-mpeg-ts-into-live-hls.md)).

Rationale unknown for proxying plain-HTTP HLS that needs no headers.

## Status

Accepted. `24cee5a` changed the film routes: plain-HTTP MP4 used to go to the MPEG-TS segmenter and failed. On Windows, films always play directly, MKV included.

## Consequences

- The proxy has to behave like a browser and a file server. Address forms and byte ranges both needed fixes.
- The route depends on what the address looks like. An address without an extension is assumed to be MPEG-TS.
- On Windows, a film's custom headers are not sent, because films skip the relay there.

## Based on

Files: `relay/relay.blood` (`Relay.prepare`), `relay/hls.blood`, `relay/film.blood`, `core/m3u.blood`, `player/player.blood`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `24cee5a` fix: play plain-HTTP MP4 films on macOS
- `059fd89` fix: serve byte ranges of proxied HLS files
- `ee0077a` fix: resolve every form of HLS address like a browser
- `3fc1f49` feat(windows): run BloodTV on Windows 10 and 11
