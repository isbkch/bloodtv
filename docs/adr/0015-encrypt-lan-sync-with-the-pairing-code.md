# 0015. Encrypt LAN sync with the pairing code, and refuse older clients

Date of decision: 2026-12-28

## Context

LAN sync saves typing long addresses with a TV remote. The library it sends holds provider logins. The first version sent the code and the library in plain text, and its web page showed the code to anyone on the network.

## Decision

Encrypt the library with a key made from a one-time key exchange and the 6-character code, so neither crosses the network readable. Stop the server after 10 wrong codes, or as soon as an old TV app sends the code in plain text. Run the server only while its dialog is open.

## Status

Accepted. Replaces the plain-text protocol from `e263823`.

## Consequences

- Mac and TV apps from before the change can't sync with newer ones. Both sides must be updated.
- Someone actively posing as the Mac could still guess the code offline. The code says this does not replace a trusted network.
- The backup file a user exports is separate, and is plain JSON that includes logins.

## Based on

Files: `core/sync.blood`, `relay/sync.blood`, `core/backup.blood`, `app/run.blood`

Commits:

- `e263823` feat(sync): add Mac-to-Android-TV QR/LAN sync & JSON backup export/import (#4)
- `6884e58` fix(sync): encrypt LAN sync, limit code guesses, and guard stale HLS requests
- `0041adc` fix: stop the sync server when another dialog replaces its own
- `90684f0` fix: a silent device on the network no longer blocks LAN sync or quitting
