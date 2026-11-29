# Phone and tablet: Watchlist and Downloads tabs

The bottom bar (the navigation rail on a tablet) now has the same tabs, in the same order, as Arc
for iPhone and iPad: **Home, Libraries, Watchlist, Downloads, Search**. Screenshots:
[`2026-11-29-phone-watchlist-downloads-tabs/`](2026-11-29-phone-watchlist-downloads-tabs/).

## What changed

- **A Watchlist tab** with the bookmark icon. It shows the profile's Watchlist as a poster grid,
  newest first, under the same top bar as Home (Arc's logo and the profile).
  - Libraries now lists only the libraries and Playlists. Its Watchlist entry has moved to the
    tab.
- **A Downloads tab** with the download icon. It shows the same list as the Downloads screen:
  free space, each download with where it's up to, and the ⋯ actions.
  - It shows only when this profile may download from this server, or already has downloads on
    the device, as on iPhone. If neither is true any more while the tab is open, the app goes
    back to Home.
  - The Downloads button has left Home's top bar, which keeps Join with a Code and the profile.
  - The "can't connect" screen's **Go to Downloads** and a download's **Go to Downloads** still
    open the Downloads screen as a page with Back. When Arc can't be reached there are no tabs,
    so it stays a page in both places for now.
- Back from Watchlist or Downloads goes to Home, as from Libraries and Search.
- **README pictures:** phone-home and phone-library in `docs/screenshots/` were retaken from the
  shared screenshot library (`MobileLiveScreenshotTest`) so they show the five tabs. The live
  library shot now shows Downloads only when the profile may download, as Home does. The film and
  show pictures have no tab bar, so they're unchanged. The website's copies are updated in
  arc-website.

## Decisions

- **Five tabs, to match Arc for iPhone and iPad** (owner's request). The first phone version
  (`2026-11-28-phone-interface.md`) had three, as Plex's phone app does, with the Watchlist in
  Libraries and Downloads in the top bar.
  - Plex keeps neither in its bottom bar (Downloads is in its menu). Arc matching itself across
    Apple and Android matters more here.
  - Five is the most Material's bottom bar allows. Each label fits on a 411dp phone (see
    phone-downloads-tab).
  - *Alternative:* keep a Watchlist entry in Libraries as well. Two ways to the same list didn't
    seem worth it.
- **Go to Downloads stays a page.** Switching to the tab from a title page would mean leaving
  that page. The page is the same screen with Back, so nothing is lost.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`: passed. core ran 234 tests
  (2 skipped), tv 134 (12 skipped) and mobile 62 (4 skipped); the skipped ones are the opt-in
  live tests.
- New screenshots: phone-watchlist and phone-downloads-tab. phone-home, phone-search and
  phone-home-watch-together now show the tabs (and the latter no Downloads button at the top).
  I looked at all of them.
- `./gradlew :mobile:recordRoborazziDebug --tests '*MobileLiveScreenshotTest*'` against the
  shared screenshot library (a scratch Arc from arc-media-server's `web/tools/screenshots.mjs
  --serve`): passed, and I looked at the home and library pictures.
- **Not tried:** a real phone or tablet. `LiveServerTest` not run (no API change).

## Logging

Nothing new: only where the Watchlist and Downloads are reached has changed.
