# Android TV Player Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Live channels reconnect by themselves, the player gets a channel panel, and playlists load from local files.

**Architecture:** Each part gets its own Kotlin file; `PlayerScreen` stays in `MainActivity.kt` and uses them. One
branch and draft PR per task, each on top of the one before.

**Tech Stack:** Kotlin, Compose, Media3 1.5.1, JUnit 4, Compose UI tests.

**Spec:** `docs/superpowers/specs/2026-12-31-android-player-design.md`

## Global Constraints

- Every new string in `values/`, `values-ar/`, `values-tr/` and `values-pl/`; release lint fails otherwise.
- Parsing stays in Blood; Kotlin does networking, files and playback.
- No new permissions. At most one upstream connection at a time.

## Review Focus

- A film that ends must not start again (Task 1).
- A provider that answers with an error page must not be asked forever (Task 1).
- Changing channel while a reconnect is waiting must not bring back the old one (Task 1).
- The playing channel isn't in the list, such as a series episode: the panel still opens and takes focus (Task 2).
- A file that isn't a playlist, or is huge, must not be added or crash the app (Task 3).

### Task 1: Reconnect (`feat/android-reconnect`)

**Files:** create `Reconnect.kt`, `src/test/.../ReconnectTest.kt`, `src/androidTest/.../PlayerTest.kt`,
`scripts/test_android`; modify `MainActivity.kt`, `build.gradle.kts`, `strings.xml` (4), `ci.yml`, `README.md`.

**Produces:** `class LiveRetry { fun after(played: Boolean, lastedMs: Long): Long? }`;
`fun canReconnect(errorCode: Int, played: Boolean): Boolean`; `class LiveConnection(player, live, scope) :
Player.Listener` with observable `reconnecting: Boolean`, `failure: PlaybackException?`, `open()` and `close()`.

- [x] Unit tests: the waits in order, the limit of three, the resets, and which errors count. See them fail, then pass.
- [x] Emulator tests against a local server: a dropped stream reconnects; a film plays once; an error page is asked for
      three times; a channel change leaves one connection and no old error.
- [x] `./scripts/build_android`, `./scripts/test_android`, commit.

### Task 2: Mini-guide (`feat/android-mini-guide`)

**Files:** create `MiniGuide.kt`, `src/androidTest/.../MiniGuideTest.kt`; modify `MainActivity.kt`,
`BloodTvViewModel.kt`, `strings.xml` (4), `README.md`.

**Produces:** `BloodTvUiState.zapList(): List<Channel>`, used by `zapChannel` too; `@Composable MiniGuide(channels,
current, nowTitle: (Channel) -> String?, onPick, onClose)`.

- [x] Emulator tests with remote keys: opens on the current channel, OK picks and closes, Back closes only the panel,
      focus stays inside, an unlisted channel still gets focus, right side in English and left in Arabic.
- [x] Implement, screenshot in English and Arabic, build, test, commit.

### Task 3: Local playlists (`feat/android-local-import`)

**Files:** create `LocalPlaylists.kt`, `src/androidTest/.../LocalPlaylistTest.kt`; modify `NativeCore.kt`
(`SavedSource.isFile`), `BloodTvViewModel.kt`, `MainActivity.kt`, `AndroidManifest.xml`, `strings.xml` (4), `README.md`.

**Produces:** `class LocalPlaylists(context) { fun read(uri): ByteArray; fun save(uri, bytes): String; fun
load(name): ByteArray; fun delete(name) }`; `BloodTvViewModel.importPlaylistFile(uri: Uri, name: String)`.

- [x] Emulator tests: import, reload after a restart, same file again, not a playlist, too large, removal deletes the
      copy, left out of backups, opened from another app.
- [x] Check what the picker does on the Android TV image; implement, build, test, commit.
