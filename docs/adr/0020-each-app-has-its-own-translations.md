# 0020. Keep separate translations in each app, and fail the build on gaps

Date of decision: 2026-12-29

## Context

Users asked for BloodTV in their language. The design compared three options: a table per app, one table shared through `core`, and files loaded at launch.

## Decision

Give each app its own table. On desktop, a missing translation doesn't compile. On Android, release lint fails. A shared table was rejected because the wording differs a lot between the apps and Android would lose that lint check. Files were rejected because gaps would show only at run time. Never translate what the provider sends.

## Status

Accepted

## Consequences

- A phrase used in both apps is translated twice.
- The apps can offer different languages. Android has Polish and the desktop doesn't; rationale unknown.
- Contributors need a build, not just a text file, to add a language.
- Text that drove app logic had to become typed state first.

## Based on

Files: `docs/superpowers/specs/2026-12-29-multi-language-design.md`, `app/text.blood`, `android/app/build.gradle.kts`

Commits:

- `ce36eee` feat: BloodTV in English, Arabic and Turkish (#18)
- `9d08b04` Add Polish to the Android TV language picker
