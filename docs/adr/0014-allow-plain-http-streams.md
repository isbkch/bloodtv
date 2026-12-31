# 0014. Allow plain HTTP to any host

Date of decision: 2026-12-27

## Context

macOS and Android block unencrypted HTTP by default. IPTV providers use it, and can redirect an HTTPS channel to any HTTP host, so the hosts can't be listed ahead of time.

## Decision

Turn off the system's HTTPS requirement for the whole app on macOS and on Android.

The reason above is recorded for macOS. Rationale unknown for Android, where no commit or comment explains the setting.

## Status

Accepted. `febfa9b` removed `NSAllowsLocalNetworking`, which made macOS ignore the wider permission, and `0663bf2` recorded why.

## Consequences

- Channels and playlists on plain HTTP work.
- Those requests, including any login in the address, can be read on the network.
- Adding `NSAllowsLocalNetworking` back would break remote HTTP streams again.

## Based on

Files: `scripts/bundle`, `android/app/src/main/AndroidManifest.xml`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `febfa9b` fix(net): allow remote HTTP playlists under ATS and surface NSURLError codes
- `0663bf2` fix(macos): allow HTTP IPTV streams and HTTPS-to-HTTP redirects (#1)
- `89a1b1d` feat(android): add Android TV APK powered by Blood native core (v0.4.0)
