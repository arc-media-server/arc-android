# Phone and tablet: card menus and full library pages

The second step of the phone and tablet interface (after #87). It adds the TV's card menu and
the rest of a library's pages to the phone, sharing the TV's code rather than copying it.

## What changed

- **Card menus.** A long press on a film, show or episode card opens its menu as a Material bottom
  sheet, with a small vibration. A title page gets the same menu from a new **More** button
  next to Mark as Watched and the Watchlist. The choices are the TV's, in the TV's order:
  - Mark as Watched;
  - add to or remove from the Watchlist;
  - Play Next and Add to Queue;
  - Add to Playlist… (the profile's own playlists);
  - Move Earlier, Move Later and Remove from Queue (Home's Queue row);
  - Remove from Continue Watching (that row only);
  - Media Info.

  A change shows on every card of that title at once. If Arc can't save it, the card goes back
  as it was. A short note at the bottom of the screen says what was queued or what failed.
- **Libraries.** A library now has the TV's tabs, as Material tabs:
  - Recommended (the server's rows);
  - Library (all its titles);
  - Folders (home videos only);
  - Collections (when it has any).

  Above the titles are a **Sort** chip and a **Filters** chip, with how many filters are on. Each
  opens a bottom sheet with the TV's choices: the sorts and their direction; Unwatched only; and
  the filters (watch status, genre, decade, quality, HDR, video and audio format, channels).
  With filters on and nothing left, the page says "Nothing matches". In Folders, Back goes up
  a folder.
- **Collections and playlists.** Each has its own page: the count (and a playlist's length), the
  description, Play and Shuffle through Arc's play queue, then the titles. **Playlists** is in
  the Libraries tab under the Watchlist, as in the TV's sidebar.
- **Shared with the TV (no change to how the TV looks or behaves):**
  - `CardActions` holds what a card menu does (saving, undoing a failed save, the queue,
    playlists, Continue Watching, Watch Together's target). The TV's `CardMenuHost` and the
    phone's `MobileCardMenuHost` both use it.
  - `titleMenuEntries` is the menu's list of choices. The TV's floating menu and the phone's
    sheet both draw it, so they can't drift apart.
  - `filterRows`, `LibraryQuery.with`, `filterName` and `filterValueName` decide which filters
    a library offers and what they're called. The TV's filter panel and the phone's sheet both
    use them.
  - The phone's library and collection pages use the TV's view models: `BrowseViewModel`,
    `CollectionViewModel` and `PlaylistViewModel`.
- Two Lucide icons were added for the chips and lists: `ArrowUpDown` and `ChevronRight`.

## Decisions

- **Long press for the menu**, as in Plex's phone app and Google's apps, with the standard
  long-press vibration. The alternative is a ⋯ button on every card. On a phone that crowds
  small posters, and Plex doesn't do it.
- **Sort and Filters as chips that open bottom sheets.** Material's guidance and Plex's phone app
  both keep the grid full-width and open the choices from the bottom. The sheets keep the TV's
  order and names. Choosing a sort or a value applies it at once; the TV works the same way.
- **The title page's More button doesn't have Rate or Play Version yet.** Both need their own
  pickers on the phone. They're in the next step, along with the player's menus.
- **Watch Together stays off the phone** until its own step, so its menu choice is not offered.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`: passed. 371 tests, 14 skipped,
  0 failures.
- New unit tests:
  - `TitleMenuEntriesTest`: the menu's order, choices left out when there's no action, which
    choices keep the sheet open, and choosing runs the action.
  - `FilterRowsTest`: which filters a library offers, the order of decades and channels, a chosen
    value staying in its list, and setting one filter at a time.
- New Roborazzi screenshots (`2026-11-28-phone-menus-libraries/`):
  - the library's tabs: Library with sort and filters, Recommended, Collections, and Folders;
  - the sort sheet, the filter sheet and a filter's values;
  - a card's menu, and Add to Playlist…;
  - Playlists and a collection's page;
  - the film page with More.

  Robolectric can't capture a bottom sheet's own window, so the sheet screenshots draw the
  sheet's contents in a stand-in sheet over the page.
- TV before and after: all 93 TV screenshots were recorded from the commit before this change
  and from this branch, and compared pixel by pixel. 90 are identical. The other 3 differ only in
  the sidebar's clock, which shows the time each run was recorded. Nothing else on the TV
  changed.
- **Nothing was tried on a phone, tablet or emulator.** Long press, the sheets, the vibration and
  Back inside a sheet are untested on a device.

## Logging

Nothing new. The shared `CardActions` logs exactly what the TV's card menu logged before, at the
same levels:

- a failed playlist load, playlist add, watched or Watchlist change, or Continue Watching
  removal is a warning, with the exception's type only;
- a failed queue change shows a note.

Titles' names and IDs are never logged.
