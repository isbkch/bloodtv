# 0008. Identify channels by their stream URL

Date of decision: 2026-12-27

## Context

Favorites, recents and resume positions are saved apart from the channel list, and have to be matched to it again.

Rationale unknown for using the URL rather than another field, such as the provider's channel id.

## Decision

Store favorites, recents and resume positions by stream URL. Android TV does the same, but keeps no recents.

## Status

Accepted

## Consequences

- Changing how a URL is built loses the user's favorites and positions. `49cd1ad` therefore escapes only the login characters that did not work before.
- Xtream stream URLs contain the user name and password, so a new password changes every URL, and the saved lists hold credentials.
- One address listed twice counts as one favorite.

## Based on

Files: `core/store.blood`, `core/xtream.blood`, `core/backup.blood`, `android/app/src/main/java/com/bloodtv/tv/BloodTvViewModel.kt`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `89a1b1d` feat(android): add Android TV APK powered by Blood native core (v0.4.0)
- `49cd1ad` fix: Xtream logins with special characters such as & # + % now work
