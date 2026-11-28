# Split the app into core, tv, mobile, app and testing modules

## What changed

The single `app` module is now five Gradle modules, still one installed app
(`org.arcmediaserver.android`):

- **core** (Android library): everything both interfaces share. That covers `ArcApplication`,
  `AppContainer`, `FormFactor`, `data/`, `playback/`, `watchnext/`, every ViewModel, the
  navigation routes (`ui/Destinations.kt`), the components and theme, and all resources
  (`core/src/main/res`). Logic that used to sit in TV screen files moved into core files of its
  own, because the phone uses it too: `PlayerMenus.kt`, `TitleMenuEntries.kt`, `LibraryFilters.kt`,
  `BrowseText.kt`, `PersonText.kt`, `Avatar.kt` and `RoomCards.kt`.
- **tv**: `ArcNavHost`, `CardMenuHost` and every TV screen.
- **mobile**: `MobileNavHost` and the phone and tablet screens (`ui/mobile/`).
- **app**: `MainActivity` (which picks tv or mobile through `FormFactor`), the manifest, signing
  and versions.
- **testing**: the screenshot fixtures and the recorded screenshot library, shared by the tv and
  mobile screenshot tests.

The Kotlin packages and `R` (core's namespace is `org.arcmediaserver.android`) are unchanged, so
imports read as before. Declarations in core that tv or mobile need are public instead of
`internal`.

## Why

The owner wants one app, not separate TV and phone apps. The split keeps it one app while giving
the phone interface its own module that can't reach into TV screens. Anything both need now has
to live in core, which stops the two interfaces drifting into copies of each other.

## Decisions

- One APK and one application id, as before. MainActivity still chooses the interface at
  startup. Plex ships one Android app for phones and TVs as well.
- Core exposes its UI libraries (Compose, tv-material, material3, media3, coil) as `api`
  dependencies, so tv and mobile don't repeat them.
- Each test module runs under `ArcApplication` (`robolectric.properties`). The screenshot tests
  set the version name themselves, since library modules have none.
- Screenshots are now written to `tv/screenshots/` and `mobile/screenshots/`.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`: everything passed.
  - core: 213 tests (2 skipped).
  - tv: 134 tests (12 skipped, the opt-in live tests).
  - mobile: 37 tests.
  - That is 384 tests in all with 14 skipped, the same count as before the split.
- `:app:assembleRelease` builds. The merged manifest keeps the package, the activity, the
  provider and picture-in-picture.
- Screenshots: 124 of the 127 are pixel-identical to the pre-split renders. The other 3 differ
  only in the sidebar clock.
- Not tried: running it on a TV, emulator or phone. Nothing user-visible changed.

## Logging

Nothing new. This change only moves code.
