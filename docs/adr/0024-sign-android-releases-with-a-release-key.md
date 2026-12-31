# 0024. Sign Android releases with a release key that the debug key approved

Date of decision: 2026-12-31

Supersedes [0011](0011-sign-android-releases-with-the-debug-key.md).

## Context

The APKs from v0.4.0 to v0.9.0 were all signed with the debug key of one Mac. If that file were lost, nobody could update in place, and every debug key has the same public password. Android refuses an update signed with a different key, unless the old key has approved the new one. Android 9, the oldest version BloodTV supports, is the first to accept such an approval.

## Decision

Sign published APKs with a dedicated release key. `android/release-key.lineage` holds the debug key's approval of it, and goes into every published APK. `scripts/build_android` signs the APK after Gradle, because Gradle can't add the approval.

The key stays on the maintainer's machine, not in GitHub: CI doesn't publish releases. A build without it keeps the debug signature and is named `-dev.apk`.

The approval leaves the debug key two rights, and no way to replace the release key:

- Installed data, so that an update can take over the app's data.
- Permission, because AndroidX adds a permission of its own to the app. Without this right Android refuses the update with `INSTALL_FAILED_DUPLICATE_PERMISSION`, although `apksigner verify` finds nothing wrong.

## Status

Accepted

## Consequences

- Copies from v0.4.0 on update in place and keep their data.
- After that update, Android refuses APKs signed only with the debug key, so going back to v0.9.0 or older means uninstalling first.
- The debug key isn't needed for releases any more.
- Losing the release key or its password ends in-place updates, so both need a backup.
- APKs carry only a v3 signature, the scheme that holds the approval.
- Anyone can still build an installable APK without secrets, but not one that installs over a published version.
- `apksigner` can't tell whether an update installs. After any change to the signing, install a published APK on an emulator and update it.

## Based on

Files: `scripts/build_android`, `android/release-key.lineage`, `android/app/build.gradle.kts`
