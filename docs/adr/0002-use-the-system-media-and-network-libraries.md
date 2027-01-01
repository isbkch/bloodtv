# 0002. Use the operating system's media and network libraries, and bundle no codecs

Date of decision: 2026-12-27

## Context

The README compares BloodTV with Electron apps (150–300 MB) and apps that bundle FFmpeg or VLC (50–120 MB). It sets out to be much smaller, with no third-party libraries on macOS.

## Decision

Play, draw and fetch with what the system ships. macOS links only Apple frameworks. Windows imports only DLLs that every Windows 10 and 11 has. Linux uses system libraries and the user's mpv, and bundles one library, `libwgpu_native.so`, which Blood's Linux renderer needs.

## Status

Accepted. The macOS check is not running in CI: `a7f2373` commented that job out as a temporary measure.

## Consequences

- Downloads are about 4 to 6 MB.
- The system decides which formats play. Windows shows no live HEVC or MPEG-2, and films in HEVC need a paid Microsoft extension. macOS has no DTS decoder, so channels with only DTS sound are silent there.
- `scripts/bundle_windows` fails on any DLL that Windows doesn't include, and Linux CI fails on unexpected libraries. On macOS, nothing in CI enforces the rule while the job is off.

## Based on

Files: `README.md`, `*/package.blood`, `scripts/bundle_windows`, `scripts/setup_linux_deps`, `.github/workflows/ci.yml`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `7cbd3c4` feat(ci): add CI workflow for macOS and Android TV builds with Blood setup
- `9d34fa1` build(linux): package BloodTV as a tarball and a .deb
- `3fc1f49` feat(windows): run BloodTV on Windows 10 and 11
- `a7f2373` chore: disable macOS CI jobs temporarily due to runner issues
