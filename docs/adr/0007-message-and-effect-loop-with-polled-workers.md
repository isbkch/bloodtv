# 0007. Run the app as a message and effect loop with polled workers

Date of decision: 2026-12-27

## Context

Playlists, guides, logos and updates load while the app is in use.

Rationale unknown for this structure, and for polling queues instead of waking the loop.

## Decision

State changes happen in one place, `App.hear`, which does no I/O and only queues effects. The window loop carries them out. Slow work runs in background workers, each with a job queue and an inbox that the loop polls.

## Status

Accepted

## Consequences

- Tests can run the whole app without a window by passing a list of messages. `5729d99` added this.
- Results can arrive after the user has moved on. `244d060` fixed several such bugs by tagging each load with the playlist it belongs to, so new kinds of loads need the same care.
- Every shared queue has to be released by hand.

## Based on

Files: `app/model.blood`, `app/run.blood`, `CLAUDE.md`

Commits:

- `08953a9` Initial release of BloodTV: native macOS IPTV player in Blood
- `5729d99` Add comprehensive test suite & LLVM PGO coverage gate (98.9% function coverage)
- `31ed409` Release BloodTV v0.2.0: XMLTV EPG, channel logos, 4-worker relay, PiP, media keys
- `244d060` fix: drop playlists and episodes that finish loading too late
