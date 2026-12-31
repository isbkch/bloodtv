# 0009. Measure coverage with a separate program and require 90%

Date of decision: 2026-12-27

## Context

Coverage comes from LLVM's profile data, which needs an instrumented build.

Rationale unknown for measuring a separate program instead of the test suite, and for the 90% threshold.

## Decision

Keep a program, `tools/cov`, that calls into every package. Build it with profiling and fail when it reaches fewer than 90% of functions. `scripts/coverage` runs the normal tests first.

## Status

Accepted. CI runs the gate on Linux only: the macOS job is commented out (`a7f2373`), and the Windows job runs the tests without it.

## Consequences

- A new function needs a call in `tools/cov` as well as a test, or coverage drops.
- The figure says that a function ran, not that its result was checked.
- Code for another system counts as uncovered. Linux started at 92.4% for that reason.

## Based on

Files: `scripts/coverage`, `tools/cov/main.blood`, `.github/workflows/ci.yml`, `CLAUDE.md`

Commits:

- `5729d99` Add comprehensive test suite & LLVM PGO coverage gate (98.9% function coverage)
- `47bd677` build(coverage): run the coverage gate on Linux
- `10e3229` ci(windows): check, test and package on Windows
- `a7f2373` chore: disable macOS CI jobs temporarily due to runner issues
