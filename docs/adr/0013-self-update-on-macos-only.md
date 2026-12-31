# 0013. Update in place on macOS only, trusting Apple's signature

Date of decision: 2026-12-28

## Context

macOS releases are signed with a Developer ID and notarized, so the app can check where a download came from. The Windows build is not signed, and Linux updates through its package.

## Decision

On macOS, fetch the latest GitHub release and replace the running app only if the checksum, bundle identifier, Developer ID team, notarization and version all pass. Swap the app in one atomic step. Offer no in-app updates on other systems.

## Status

Accepted for macOS, Windows and Linux. Android TV updates itself too since [0025](0025-update-in-place-on-android.md).

## Consequences

- Changing the bundle identifier or the signing team stops updates for every installed copy.
- An older build can't be passed off as an update, even when validly signed.
- The checksum is skipped when GitHub reports none. The signature checks still apply.
- The app contacts GitHub at launch unless the user turns that off.

## Based on

Files: `app/update.blood`, `core/update.blood`, `app/view.blood` (`shows_update_button`), `README.md`, `CLAUDE.md`

Commits:

- `358b71a` chore(macos): add Developer ID signing and Apple notarization to bundle script
- `ae97a04` feat(macos): add in-app update check and self-install from GitHub Releases (#5)
- `2df4690` feat(linux): file pickers, XDG data folder, fullscreen and Linux copy
- `59999ce` Merge main into feat/linux, and fix what the review found
