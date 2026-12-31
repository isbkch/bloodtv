# Android TV: in-app updates

**Why:** updating means downloading an APK and sideloading it again, so most TVs stay on an old version. Releases now
have a release key (ADR 0024), so Android accepts one over another. This is the last Android item of the v1.0.0 roadmap.

## What it does

- **Finds.** BloodTV asks GitHub for the latest release at launch, as the Mac app does. A switch in the update dialog
  turns that off. A failed check at launch says nothing.
- **Tells.** Only the side menu changes: "Check for Updates" becomes "Update to 0.9.2". Nothing appears over a channel.
- **Downloads.** Starts when the user chooses Install Update, and goes on if they close the dialog. The APK must come
  from this repo's GitHub releases, match GitHub's SHA-256, be `com.bloodtv.tv`, carry the version the release names, and
  have a higher version code than the installed one. A checked download is kept and used again until it is installed.
- **Installs.** Opens Android's installer if the dialog is still open. Otherwise it waits for Install Update again.
  Android compares the signing keys, asks the user to confirm, and the first time to allow installs from BloodTV.
  The installer runs in its own task. In BloodTV's, Android 9 closes it with the app and the Open button never shows.
- **Other builds.** A build without the release key (`-dev.apk`, debug) shows no update row and never asks GitHub.

## Approaches

- **Android's installer screen** (chosen): it handles the "allow installs" step and ends with an Open button.
- **A `PackageInstaller` session inside the app:** reports why an install failed, but Android closes BloodTV on success
  and leaves the user on the home screen. The "allow installs" step would be ours to build.

## Shared code

`core/update.blood` reads the release for both apps; the caller names the file it wants. `core_ffi` exports it with the
version comparison. Downloading, checking the APK and opening the installer are Kotlin, as other Android I/O is.

## Limits

- v0.9.0 and older have no updater: the first release with one has to be sideloaded.
- Many TVs have no browser, so "What's New" shows only where an app can open the page.
- Android may close BloodTV when the user allows installs. The kept download makes the second try quick.
- A device can lack the screen for allowing installs. The dialog then says so, since the installer closes in silence.

## Not included

Installing without asking, download progress, checks while the app stays open, updates on Windows and Linux.
