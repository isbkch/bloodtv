# 0001. Write the desktop apps and the shared core in Blood, pinned to one version

Date of decision: 2026-12-27

## Context

The app needs a language and UI toolkit. Blood is pre-alpha (`SECURITY.md`).

Rationale unknown for choosing Blood, and for pinning an exact version. The README says only that BloodTV was inspired by Bloodstream.

## Decision

Write the desktop apps and the shared core in Blood, using its own `ui` toolkit. Pin one exact toolchain version for the whole workspace.

## Status

Accepted. The pin has moved from 0.0.25 to 0.0.29.

## Consequences

- Upgrades can break the build. A rename in Blood 0.0.26 stopped the workspace from loading until the code followed.
- Gaps in the toolkit are worked around in the app (see [0021](0021-order-arabic-text-in-the-app-on-windows.md)).
- LAN sync and update checksums rely on Blood's `std.crypto`, which upstream says is unaudited.
- Blood builds Android code for arm64 only, so the emulator tests can't run on the x86_64 CI runners.

## Based on

Files: `workspace.blood`, `SECURITY.md`, `README.md`, `.github/workflows/ci.yml`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `d70b6f7` fix: use ui.Size after the Blood 0.0.26 rename
- `4b25b6b` chore: address blood-scanner findings (pin CI actions, add SECURITY.md, package versions, .blood/ ignore) (#16)
- `9177429` feat: reconnect dropped live channels on Android TV
- `fe209ec` chore: update Blood to 0.0.28
