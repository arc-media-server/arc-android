# Artwork colours behind title pages, Arc's grey blend behind the rest

## What changed

As on the Apple TV, iPhone and iPad:

- **Title pages (TV and phone)** take their colours from the title's artwork. The app reads
  `GET /api/v1/items/{id}/artwork/palette` (four colours, one per quarter of the backdrop; an
  episode shown with its show's backdrop uses the show's). Each colour is toned so white text
  stays readable: the hue kept, saturation at most 0.55, brightness between 0.12 and 0.30
  (`ArtworkWash`, the same sums as ArcKit's `RGB.toned()`, with the same test cases). The four are
  blended corner to corner behind the whole page (`PageWash`) and fade in over 0.8 s.
  - TV: shown once the page scrolls and the backdrop dims, so the episodes and cast keep the
    artwork's colours.
  - Phone: the artwork now fades into the page's colours at its foot instead of into black.
- **Every other page** gets Arc's soft grey blend (`ArcColors.Wash`: #25282D, #222429, #1B1B1D,
  #1E1F1E, the Apple app's), instead of the flat #0B0B10: the TV's root, and on the phone the
  tabs (Home, Libraries, Watchlist, Search). A title page shows it until its colours arrive, or
  when Arc has none.

Screenshots: `docs/changes/2026-11-29-artwork-wash/`.

## Why

The owner asked for Android to match the Apple app's backgrounds.

## Decisions

- **The same toning and the same grey as the Apple app**, so a title looks alike on both. Plex
  does this too (its "Ultra Blur" backgrounds); Arc's server already gives the colours.
- **TV backdrop shading is unchanged.** The TV's full-screen artwork still darkens to Arc's black on
  its left and foot for the text over it; the colours show once the page scrolls. The alternative
  (shading to the artwork's colours) would reload the picture when the colours arrive.
- **Settings, Downloads and sign-in on the phone keep the flat colour** for now (their own bars
  and list rows are painted that colour); they can follow.
- No colour in controls: the blend is the page background only.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`: all pass, including the new
  `ArtworkWashTest`, and the new shots `tv-show-episodes-wash` and `phone-show-wash`. Looked at
  them and at Home on both.
- Not tried on a real TV or phone, or against a real Arc (the palette call was already covered by
  `ArcApiTest`).

## README pictures

Retaken from the shared screenshot library (arc-media-server's `web/tools/screenshots.mjs --serve`,
a throwaway local Arc; `LiveScreenshotTest` and `MobileLiveScreenshotTest`), now drawn on the
grey blend as the app is, with the phone's title pages waiting for their artwork's colours.

## Logging

A palette that fails to load logs at debug (the error's type only); the page keeps the grey.
Nothing at info.
