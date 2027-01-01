# Drop playlist files on the window (macOS and Windows)

**Why:** a playlist file is usually already visible in Finder or Explorer. Dropping it on BloodTV is quicker than finding
it again in a file dialog. It is on the roadmap.

## What it does

- **Drop** one or more `.m3u` or `.m3u8` files anywhere on the main window. All are added and the last one is shown.
- **A playlist that is already there** is read again, not added twice.
- **Files are read before they are added.** One that can't be read or has no channels is left out, and the notice names
  it. The rest are still added.
- **Other files** are ignored next to a playlist. Without one, the notice says which files BloodTV opens.
- **A channel that is playing** keeps playing. An open "add source" dialog closes once a playlist is added.
- **+ File** goes the same way. Until now it added a file without channels as an empty playlist.

## Approaches

- **A small hook on each system (chosen):** only system features, but Linux has to wait.
- **Drops in Blood's toolkit:** all three systems, but depends on another project and an upgrade of Blood.
- **A workaround for X11 only:** fragile, and nothing on Wayland.

## How it's built

- `window/drop.blood`: `DropZone` with `open`, `poll` and `close`. On macOS it is an empty view under the interface that
  accepts files. macOS looks for a drop target by itself, so clicks still reach the interface. On Windows `win_shim.c`
  takes `WM_DROPFILES`. Elsewhere it does nothing.
- `app/`: the window loop turns dropped paths into `Msg.DropFiles`; `Effect.AddFiles` reads the files and adds them.
- No overlay: the system shows its copy cursor over the window.

## Limits

- **Linux:** Blood 0.0.28 refuses drops on Wayland and ignores them on X11.
- Windows doesn't let a program without administrator rights drop files on one that has them.

## Not included

Dropping links or backups, opening playlists by double-click or from the Dock, and the floating window.
