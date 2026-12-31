# 0026. Take dropped files with a small hook on each system

Date of decision: 2026-12-31

## Context

Blood's toolkit has no event for files dropped on a window. On Linux its window code refuses drops on Wayland and ignores them on X11.

## Decision

On macOS, put an empty view that accepts files under the interface. macOS looks for a drop target apart from the mouse, so clicks don't reach that view. On Windows, handle `WM_DROPFILES` in `win_shim.c`. The window loop polls both, as it does the menu and the media keys.

The alternatives were to add drops to the toolkit, which depends on another project and an upgrade of Blood, and an X11 workaround that would do nothing on Wayland.

## Status

Accepted

## Consequences

- No new libraries.
- Linux has to wait for Blood. If the toolkit gains drops, both hooks can go.
- Files are read before they are added, also through + File, so one without channels no longer becomes an empty playlist.
- The system's copy cursor is the only sign that a drop will work.

## Based on

Files: `docs/superpowers/specs/2026-12-31-drop-playlists-design.md`, `window/drop.blood`, `window/win_shim.c`, `app/run.blood`
