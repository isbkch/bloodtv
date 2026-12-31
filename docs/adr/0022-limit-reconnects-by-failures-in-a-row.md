# 0022. Limit reconnects by failures in a row, not in total

Date of decision: 2026-12-31

## Context

Providers drop live connections now and then. The relay used to give up after three drops in total, so a channel left on for an evening froze with no error. A stalled stream had the opposite fault: its limit was reset on every reconnect and never applied.

## Decision

Reconnect a dropped live channel for as long as connections keep delivering, and give up after three in a row that bring nothing. Wait longer, up to 10 seconds, when a provider keeps hanging up. Separately, on desktop, reconnect a stalled stream at most twice, and allow two more only after 30 seconds of steady play or a manual retry.

## Status

Accepted. Replaces the limit on total drops from `08953a9`.

## Consequences

- Live channels survive a long evening, and a dead channel ends with an error.
- Films get no such allowance on the relay, because each new connection starts them from the beginning. Android shows a film's error at once.
- Android repeats the drop rules in Kotlin and turns off ExoPlayer's own retries for these streams, so the two don't add up.

## Based on

Files: `relay/relay.blood` (`Retry`), `app/model.blood` (`Watching`), `android/app/src/main/java/com/bloodtv/tv/Reconnect.kt`, `docs/superpowers/specs/2026-12-31-android-player-design.md`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `71fa83b` fix: keep reconnecting a live channel however often the provider drops it
- `f52d61c` fix: stop reconnecting a stalled stream after two tries
- `9177429` feat: reconnect dropped live channels on Android TV
