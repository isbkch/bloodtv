# 0012. Cache playlists and guides in SQLite as packed blocks, not rows

Date of decision: 2026-12-28

## Context

Large providers have tens of thousands of channels and programmes. The cache exists so that the app starts at once with those. The first version stored one row per channel and per programme, about 95,000 inserts for a large provider. The app always loads a whole playlist or guide anyway.

## Decision

Use `bsqlite`, a SQLite written in Blood, which adds no outside library. Pack 1,000 channels into each row and spread a guide over 32 rows, so a large provider takes about 50 inserts. Treat the cache as disposable: favor speed over surviving a power cut, and refresh after 6 hours.

Rationale unknown for the 6-hour limit.

## Status

Accepted. Replaces the row-per-item layout from `470527b`; older caches are converted when opened.

## Consequences

- In the repo's paired benchmark of the whole round of speed work, the median time to save a playlist fell from 1,393 to 43 ms, and a guide from 1,352 to 44 ms.
- SQL can't search inside a block. Filtering unpacks blocks one at a time in Blood.
- The packed format is BloodTV's own, so changing it needs a conversion step.

## Based on

Files: `app/cache.blood`, `tools/bench/results/paired-before.tsv`, `tools/bench/results/paired-after.tsv`

Commits:

- `470527b` feat(cache): add pure-Blood bsqlite channel & EPG cache (#2)
- `0b9dc21` perf(cache): store playlists and guides as packed blocks instead of rows
- `8f1b46d` perf(cache): save a guide in 32 rows and one transaction
- `090dba9` perf(bench): record the results after the speed work
