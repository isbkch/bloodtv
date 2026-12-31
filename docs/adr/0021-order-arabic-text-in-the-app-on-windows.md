# 0021. Put Arabic text in display order inside the app on Windows

Date of decision: 2026-12-29

## Context

Blood's Windows toolkit draws every line from left to right and doesn't join Arabic letters. On the other systems text is passed to the toolkit in its normal order.

## Decision

On Windows, reorder the text, join its letters and break its lines in BloodTV before giving it to the toolkit. Do nothing on other systems.

## Status

Accepted

## Consequences

- All on-screen text must go through the helpers in `app/view.blood`. Text that skips them reads wrongly on Windows only.
- The app has to know the width of wrapped text, because lines must be broken before they are reordered.
- Arabic typed into a text field still shows in reverse while typing.

## Based on

Files: `app/visual.blood`, `app/view.blood`, `README.md`, `CLAUDE.md`

Commits:

- `3fc1f49` feat(windows): run BloodTV on Windows 10 and 11
- `b6fb5a9` docs: install, build and limits of the Windows app
