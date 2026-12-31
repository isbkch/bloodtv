# 0018. Open the relay to the local network on macOS, for AirPlay only

Date of decision: 2026-12-29

## Context

An Apple TV fetches the stream itself, so it can't reach a relay that listens only on the Mac. Provider URLs often contain credentials, and other devices share the network.

## Decision

On macOS, listen on the network but answer other devices only while video is on an AirPlay device. Give each channel its own access token, and encrypt the provider addresses inside playlists. On Linux and Windows, listen on the local machine only.

## Status

Accepted. Replaces the localhost-only relay and its single per-launch token from `08953a9`.

## Consequences

- An address seen on the network doesn't unlock the next channel.
- A TV may ask before the app notices AirPlay has started, so a valid request waits up to half a second.
- Relayed media still travels over HTTP. The README tells users to stay on a trusted network.
- If a playlist address can't be protected, the relay returns an error rather than the original address.

## Based on

Files: `relay/relay.blood`, `relay/peer.blood`, `relay/hls.blood`, `app/run.blood`, `README.md`

Commits:

- `422f05a` feat(player): AirPlay to Apple TV
- `dcdd5c1` fix(relay): give AirPlay peers a grace period at route start
- `191275c` fix(airplay): scope relay access to each channel and keep route state in sync
- `59999ce` Merge main into feat/linux, and fix what the review found
