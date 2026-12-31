# 0016. Keep one desktop codebase, with platform checks written inline

Date of decision: 2026-12-29

## Context

The app was macOS-only when Linux was added, and Windows followed. A build fails if it can reach a symbol that belongs to another system.

## Decision

Build all three desktop apps from the same packages. Start each platform-specific entry point with an inline check of the target system, so Blood drops that code from other builds. Offer all platforms' services everywhere, and hide the player behind one `Player` type.

## Status

Accepted

## Consequences

- The check can't be moved into a helper function, because Blood then keeps the code. The repetition is deliberate.
- A new service must be added to every `provide` list. Forgetting `main` needed its own fix (`6b4ddb3`).
- Code written for one system can break another. The merge in `59999ce` repaired several macOS assumptions on Linux.

## Based on

Files: `player/player.blood`, `window/plane.blood`, `sources/session.blood`, `program/main.blood`, `CLAUDE.md`

Commits:

- `9faef95` feat(linux): keep macOS-only code out of Linux builds
- `0ea1928` feat(player): play channels in one persistent mpv on Linux
- `6b4ddb3` fix(program): provide LinuxShell in main
- `cfbbacb` ci+docs: Linux CI job and Linux install/build docs
- `59999ce` Merge main into feat/linux, and fix what the review found
- `3fc1f49` feat(windows): run BloodTV on Windows 10 and 11
