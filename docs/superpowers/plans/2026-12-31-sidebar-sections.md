# Side menu sections Implementation Plan

**Goal:** list every live, movie and series group in the desktop side menu, in sections that open in place.

**Architecture:** `core` counts and filters by kind and group. `App` holds the three group lists, the open section and
filters that name both the kind and the group. `view.blood` draws from that. No new effects or stored data.

**Spec:** `docs/superpowers/specs/2026-12-31-sidebar-sections-design.md`. Executed in one session, task by task.

## Global constraints

- Blood 0.0.28. All on-screen text goes through `on_screen()`, `button()` or `wrapping()`.
- New text has English, Arabic and Turkish. Provider names are never translated. Arabic mirrors the layout.
- `core_ffi` output and Android stay as they are.
- New functions need a call in `tools/cov/main.blood` as well as a test.

## Review focus

- A live group and a movie group with the same name ("Movies" is also core's name for films without a category):
  each shows only its own kind. Task 1.
- Search on a later page of series, or a search with fewer pages: the page goes back into range. Task 2.
- A playlist with series but no channels, or with only films: its content is still reachable. Task 2.
- Choosing a group while a series is open: the group's list shows, not the open series. Task 2.
- The menu's cached rows after a section opens or the language changes: never stale. Task 3.

### Task 1: counts and filters by kind (`core/store.blood`, `core/core_tests.blood`)

- `kind_group_counts(channels: [Channel], is_vod: bool) -> Vec<GroupCount>`; `series_group_counts(series: [SeriesItem])
  -> Vec<GroupCount>`. First-seen order. No group: "All Channels", or "Series" for series.
- `filter_kind(channels: [Channel], is_vod: bool, group: str, query: str) -> Vec<u64>`; an empty `group` means all.
  `filter_vod_channels(channels, query)` stays and calls it.
- `filter_series(series: [SeriesItem], group: str, query: str) -> Vec<u64>`: `group` is new.
- [x] Tests first: "groups and filters keep live channels, films and series apart".

### Task 2: state (`app/model.blood`, `app/app_tests.blood`)

- `enum Section { Live, Movies, Series }`; `NavFilter` gains `Live`, `VodGroup(str)`, `SeriesGroup(str)`; `Group(str)` is
  a group of live channels. `Msg.ToggleSection(Section)`.
- `App`: `groups` (live), `vod_groups`, `series_groups`, `open_section: Option<Section>`, `menu_turn: u64` (raised when a
  section opens, so the menu's scroll starts at the top).
- `App.has_sections() -> bool`: there are series, or both live channels and films. `App.on_series() -> bool`.
  `App.shown_count() -> u64`: rows behind the page buttons, series or channels.
- Choosing any filter closes an open series and goes to page 0. `CloseSeries` keeps the page.
- [x] Tests first: opening and closing, first click after loading, same names, paging 250 series, single-kind playlists.

### Task 3: menu and series pages (`app/view.blood`, `app/text.blood`, `app/run.blood`, tests)

- One scroll area holds All Channels, Favorites and the sections or the plain groups. No 200 limit.
- Section rows have an arrow; their groups are indented; "Movies · " is dropped under Movies.
- The series list draws the current page and the page bar. The heading counts series, not channels, while on series.
- Text: `LiveTv` and `SeriesCount(u64)`.
- `look sections`: a playlist with all three kinds, Movies open.
- [x] Tests: click a section and a group in the scene; cached rows match fresh ones; time 2,000 groups.

### Task 4: finish

- Coverage harness, README and CLAUDE.md page list. `blood check`, `blood lint`, `scripts/coverage`, `scripts/bundle`,
  the Windows IR build, and renders in English and Arabic at both window sizes.
