# 0003. Turn raw MPEG-TS channels into live HLS on the user's machine

Date of decision: 2026-12-27

## Context

Many IPTV channels are endless raw `.ts` streams. AVPlayer doesn't play those, but it does play HLS made of MPEG-TS segments. BloodTV bundles no player of its own ([0002](0002-use-the-system-media-and-network-libraries.md)).

## Decision

Run a small HTTP server inside the app. It cuts the incoming stream into segments, without re-encoding, and serves them to the system player as a live HLS playlist. Cut at keyframes, and by size only when there are none to be found.

## Status

Accepted. Used on macOS and, since `3fc1f49`, on Windows. Linux doesn't need it (see [0019](0019-play-through-one-long-lived-mpv-on-linux.md)).

## Consequences

- BloodTV owns stream problems a media library would normally hide. Radio without video, high bitrates and clock jumps each needed a fix. So did DVB's AC-3 and E-AC-3: AVPlayer decodes them, but only under other stream types, so on macOS the segmenter changes the type in the PMT.
- Playback can't start until the first segment is complete.
- The most recent segments are held in memory.

## Based on

Files: `core/ts.blood`, `relay/relay.blood`, `README.md`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `3fc1f49` feat(windows): run BloodTV on Windows 10 and 11
- `b9894db` fix: start radio channels without waiting for 2 MB of sound
- `3788118` fix: cut high bitrate channels at keyframes
- `85ed31e` fix: keep a live channel playing when its clock jumps
