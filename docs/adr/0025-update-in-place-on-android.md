# 0025. Update in place on Android TV through Android's installer

Date of decision: 2026-12-31

Changes [0013](0013-self-update-on-macos-only.md) for Android TV.

## Context

Updating the TV app meant sideloading an APK again, so most TVs stayed on an old version. Since [0024](0024-sign-android-releases-with-a-release-key.md) every release has the same key, so Android accepts one over another.

## Decision

Ask GitHub for the latest release at launch, as the Mac app does, and show an update only in the side menu. When the user chooses it, download the APK, compare its checksum, app ID and version, and open Android's own installer.

The alternative was a `PackageInstaller` session inside the app. It says why an install failed, but Android closes the app on success and leaves the user on the home screen, and the "allow installs" step would be ours to build.

## Status

Accepted

## Consequences

- Android compares the signing keys, so BloodTV doesn't check the signature itself.
- The user confirms every update, and allows installs from BloodTV the first time. Where the device has no screen for that, the dialog says so.
- Builds without the release key offer no updates: no release would install over them.
- v0.9.0 and older have no updater, so their users sideload once more.
- The app contacts GitHub at launch unless the user turns that off.

## Based on

Files: `android/app/src/main/java/com/bloodtv/tv/Updates.kt`, `core/update.blood`, `docs/superpowers/specs/2026-12-31-android-in-app-updates-design.md`
