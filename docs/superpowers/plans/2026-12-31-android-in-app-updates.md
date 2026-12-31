# Android in-app updates Implementation Plan

**Goal:** BloodTV on Android TV finds, downloads and installs its own GitHub releases.

**Architecture:** `core` reads the release and compares versions, exported through `core_ffi`. `Updates.kt` downloads,
checks the APK and opens Android's installer. The view model holds the stage; the side menu and a dialog draw it.

**Spec:** `docs/superpowers/specs/2026-12-31-android-in-app-updates-design.md`. Executed in one session, task by task.

## Global constraints

- Blood 0.0.28, minSdk 28, no new Gradle dependencies.
- New text in English, Arabic, Turkish and Polish. Release lint fails on a missing one.
- New Blood functions need a call in `tools/cov/main.blood` as well as a test.
- Release certificate SHA-256: `3eb4ee9ecf5bafc62a88cdba16b6a7254aab75836ddf735d1e8f93e0e41e6a62`, as in
  `scripts/build_android`. Downloads only from `https://github.com/isbkch/bloodtv/releases/download/`.

## Review focus

- The download is cut short or changed: nothing reaches the installer, the file is deleted, and trying again works. Task 2.
- A release without an APK, or only a `-dev.apk`: no update at launch, and a plain message when asked. Tasks 1 and 2.
- The dialog is closed, or a channel is playing, when the download ends: the installer doesn't open. Task 3.
- Android closes BloodTV after the user allows installs: the kept APK is used, not fetched again. Tasks 2 and 4.
- No network at launch: no message, and the row still says "Check for Updates". Task 3.

### Task 1: the release in the shared core

Files: `core/update.blood`, `core/core_tests.blood`, `core_ffi/ffi.blood`, `core_ffi/ffi_tests.blood`, `app/update.blood`,
`app/view.blood`, `app/run.blood`, `app/app_tests.blood`, `tools/cov/main.blood`, `bloodtv_jni.c`, `NativeCore.kt`.

- `UpdateInfo.zip_url` becomes `download_url`. `parse_release_json(raw: str, suffix: str) -> Option<UpdateInfo>`.
  `ANDROID_ASSET_SUFFIX = "-android-tv-arm64.apk"`.
- `android_release_json_str(raw: str, current: str) -> str`: `{"newer":bool,"release":{…}}`, or "" when unreadable.
  Export `bloodtv_android_release_json(raw, current, out_len)`.
- `NativeCore.androidRelease(raw: ByteArray, current: String): ReleaseCheck?` with
  `Release(version, pageUrl, downloadUrl, sha256)` and `ReleaseCheck(newer, release)`.
- [ ] Tests first: the same JSON gives the Mac zip or the APK by suffix; a `-dev.apk` alone gives no download.

### Task 2: download and checks

Files: create `Http.kt` (the view model's `httpGetBytes` and `HttpStatusException`, with a size limit) and `Updates.kt`;
test `UpdatesTest.kt` (emulator).

- `class Updates(context, api, downloads)`: `supported(): Boolean`, `latest(): ReleaseCheck?`,
  `download(release: Release): File` (throws `UiException`), `clear()`, `installer(apk: File): Intent`.
- Files go to `cacheDir/updates/`, written under a temporary name and renamed once checked.
- Manifest: `REQUEST_INSTALL_PACKAGES`, and a `FileProvider` for that folder only.
- [ ] Tests first, with the installed app's own APK served by `StreamServer`: a wrong checksum, another address, a wrong
  version, a version that isn't newer, and a second call that fetches nothing.

### Task 3: stage, menu row and dialog

Files: `BloodTvViewModel.kt`, `MainActivity.kt`, `UpdateDialog.kt`, four `strings.xml`; tests in `UpdatesTest.kt`.

- `sealed interface UpdateStage { Idle; Checking; UpToDate; Available(release); Downloading(release); Failed(text) }`.
  State: `updates: UpdateStage`, `canUpdate`, `autoUpdateCheck`, `showUpdateDialog`, `installerFor: File?`.
- `installerFor` is set only while the dialog is open. The dialog opens the installer and clears it.
- [ ] Tests first: a failed check at launch stays Idle; the row and dialog per stage; closing the dialog holds the
  installer back; the Arabic dialog.

### Task 4: finish

- README, ADR 0025 (0013 superseded in part), CLAUDE.md, roadmap.
- `blood check`, `blood lint`, `scripts/coverage`, `scripts/bundle`, `scripts/build_android`, Android unit tests,
  `scripts/test_android`.
- By hand, on Android 9 and 14 emulators with release-signed builds from a scratch copy that asks a local server: update
  from one version to the next with a playlist saved, the "allow installs" step, and a real check against GitHub.
