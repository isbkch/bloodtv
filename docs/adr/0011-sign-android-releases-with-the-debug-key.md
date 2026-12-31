# 0011. Sign Android releases with the debug key

Date of decision: 2026-12-27

## Context

The APK is sideloaded, and Android installs only signed apps. No release keystore is set up. A comment in the build file gives the reason: sideloading should work out of the box.

## Decision

Sign release builds with the standard Android debug key until a dedicated release key exists.

## Status

Superseded by [0024](0024-sign-android-releases-with-a-release-key.md). It was accepted as a stopgap.

## Consequences

- Anyone can build an installable release APK without secrets.
- The README ties two things to the missing key: updating in place without trouble, and in-app updates on Android TV.

## Based on

Files: `android/app/build.gradle.kts`, `README.md`

Commits:

- `89a1b1d` feat(android): add Android TV APK powered by Blood native core (v0.4.0)
- `b1c6e90` docs: add v1.0.0 roadmap and contributing guide to README
- `ae97a04` feat(macos): add in-app update check and self-install from GitHub Releases (#5)
