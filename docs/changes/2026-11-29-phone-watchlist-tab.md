# Phone and tablet: a Watchlist tab

The Watchlist now has its own tab in the bottom bar (the navigation rail on a tablet), between
Libraries and Search: **Home, Libraries, Watchlist, Search**. This is the same set of tabs, in the
same order, as Arc for iPhone and iPad. Screenshots:
[`2026-11-29-phone-watchlist-tab/`](2026-11-29-phone-watchlist-tab/).

## What changed

- **A Watchlist tab** with the bookmark icon. It shows the profile's Watchlist as a poster grid,
  newest first, under the same top bar as Home (Arc's logo and the profile).
- **Libraries** now lists only the libraries and Playlists. The Watchlist entry that was there
  has moved to the tab.
- Back from the Watchlist tab goes to Home, as from Libraries and Search.

## Decisions

- **A fourth tab, to match Arc for iPhone and iPad** (owner's request). The first phone
  version (`2026-11-28-phone-interface.md`) put the Watchlist inside Libraries, with three tabs as
  Plex's phone app has.
  - Plex keeps its Watchlist outside the bottom bar. Arc matching itself across Apple and Android
    matters more here, and Material allows three to five tabs.
  - *Alternative:* keep the Watchlist in Libraries too. Two ways to the same list didn't seem
    worth it, so it lives only in the tab.
- **Downloads stays a button in Home's top bar.** Arc for iPhone also has a Downloads tab, shown
  only when the profile can download or has downloads. That's a separate change if wanted.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`: passed. core ran 234 tests
  (2 skipped), tv 134 (12 skipped) and mobile 61 (4 skipped); the skipped ones are the opt-in
  live tests.
- New screenshot: phone-watchlist. phone-home and phone-search now show four tabs. I looked at
  all three.
- **Not tried:** a real phone or tablet. `LiveServerTest` not run (no API change; the tab uses
  the same `GET /watchlist` call as before).

## Logging

Nothing new: only where the Watchlist is reached has changed.
