# 0010. Share only the pure core with Android TV, through a stateless C interface

Date of decision: 2026-12-27

## Context

Android TV reads the same playlists and guides as the desktop apps. `CLAUDE.md` gives the reason for sharing that code: both platforms get it.

## Decision

Keep parsing, guide and search code in `core`, which has no system access. Export it to Android as functions that take bytes or JSON and return JSON, and keep no state between calls. The Android app is written in Kotlin and does its own screens, networking and playback, using Media3 ExoPlayer, which plays MPEG-TS, HLS and MKV itself.

Rationale unknown for JSON as the exchange format.

## Status

Accepted

## Consequences

- Android needs no relay.
- Adding a function means editing the Blood export, the C bridge and the Kotlin wrapper.
- Behaviour outside the core is written twice and must be kept in step. Reconnect rules and login escaping both exist in Blood and in Kotlin.

## Based on

Files: `core/package.blood`, `core_ffi/ffi.blood`, `android/app/src/main/cpp/bloodtv_jni.c`, `android/app/src/main/java/com/bloodtv/tv/NativeCore.kt`, `android/app/build.gradle.kts`, `README.md`, `CLAUDE.md`

Commits:

- `89a1b1d` feat(android): add Android TV APK powered by Blood native core (v0.4.0)
- `fb98bde` chore: update .gitignore to exclude CLAUDE.md and add CLAUDE.md for project guidance
- `49cd1ad` fix: Xtream logins with special characters such as & # + % now work
- `9177429` feat: reconnect dropped live channels on Android TV
