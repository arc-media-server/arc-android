# README: phone and tablet pictures

The README shows the phone interface for the first time: Home, a film's page, a show's page and
the Movies library, in a row of four under the TV pictures. [Pictures](2026-11-29-phone-readme-pictures/).

## What changed

- **`MobileLiveScreenshotTest`** (`mobile/src/test/.../screenshots/`): the phone's real screens
  (`MobileShell`, `MobileDetailsRoute`, `MobileLibrary`) with the real `ArcApi` and Coil loading
  real artwork, against the shared screenshot library (arc-media-server's `docs/SCREENSHOTS.md`),
  on a 411x891dp phone. It writes `mobile/screenshots/readme-phone-*.png`, copied into
  `docs/screenshots/phone-*.jpg` at 600 wide. Opt-in like the TV's: skipped unless the library's
  server is running.
- **Different titles from the TV's pictures:** Oppenheimer (part-way through) and Stranger Things,
  where the TV shows Dune: Part Two and Breaking Bad, so the two sets don't repeat each other.
- **Shared session, not a copy:** the sign-in, the plain session store, the image-load counter,
  the "wait until every picture has loaded" step and the player's state moved from the TV's
  `LiveScreenshotTest` into `testing/`'s `LiveLibrary`, which both tests use. The TV test draws
  the same pictures as before.

## Decisions

- **No player picture.** The phone's player is drawn over the episode's still (Robolectric can't
  play video), and held sideways the still is small and blurry. Four portrait screens read better.
- **Renders, not captures:** like the TV's README pictures, these are Robolectric renders of the
  real screens, not emulator or device captures (this container has no KVM for an emulator).

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug` with the library running: passed,
  428 tests, 3 skipped, 0 failed.
- Live tests against the shared library (arc-media-server main, `--serve`): the phone's four
  pictures drew with 0 failed images; the TV's `LiveScreenshotTest` still passes after the move.
- I looked at every picture.

## Logging

None: test code, pictures and documentation only.
