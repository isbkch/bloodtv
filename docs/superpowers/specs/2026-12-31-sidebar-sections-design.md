# Desktop side menu: Live TV, Movies and Series sections

**Why:** a user asked to navigate by group in the left menu. Groups are there, but the menu stops after 200, and an
Xtream account's live groups come first. On a real playlist (395 live groups, 121 movie, 118 series) no movie group is
reachable, series groups are never listed, and the series page shows only the first 100 of 25,873 titles.

## What it does

- **Sections.** Under All Channels and Favorites come Live TV, Movies and Series, each with its count. Clicking one opens
  it, lists its groups below it and shows everything in it on the right. One is open at a time. Clicking the open one
  again closes it and leaves the right side as it is. If the right side shows something from outside the open section
  (as after a playlist loads), the first click shows the section and only the next one closes it.
- **Groups.** Every group is listed, in the provider's order, with its count. Under Movies the "Movies · " prefix is
  dropped, because the section already says it. Clicking a group shows only that group.
- **When a playlist loads,** All Channels is selected and Live TV is open, so live groups are in view as they are now.
- **Playlists with one kind of content** (most M3U files) keep today's plain list of groups, without sections. An empty
  section is not shown.
- **Room.** All Channels, Favorites and the sections scroll together. Today the first rows are fixed, which would leave no
  space for groups in the smallest window. Opening a section scrolls the menu back to the top, where its name is.
- **Series pages.** The series list gets the same Previous/Next bar as channels. Going back from a series returns to
  the same page.
- **Search** stays inside whatever is selected, as today.

## Approaches

- **Sections that open in place (chosen):** always shows where you are; an open section can still be a long scroll.
- **The menu changes to the section, with Back:** more room for groups, but an extra click to switch sections.
- **One list without the limit:** the smallest change, but 634 groups in one scroll with series at the bottom.

## How it's built

- `core/store.blood`: group counts for live channels, movies and series, and a series filter by group.
- `app/model.blood`: filters for Live and for a series group, the open section, and series paging.
- `app/view.blood`: the sections and the series pager. New text in English, Arabic and Turkish; Arabic mirrors the arrow.
- Tests for the counts, filters, opening and closing, and paging; the coverage harness; a `look` page for the sections,
  checked in English and Arabic and at the smallest window size. The menu is also timed with 2,000 groups, since the
  200 limit may have been there for speed.

## Not included

Android TV (its own change, because the remote needs its own design), searching or hiding groups, remembering the open
section between launches, and any change to what All Channels contains.
