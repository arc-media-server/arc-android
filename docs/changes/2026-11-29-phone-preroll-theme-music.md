# Phone and tablet: pre-roll videos and theme music

The phone and tablet now get the two things the TV already had: pre-roll videos before a film,
and theme music on title pages. Screenshots:
[`2026-11-29-phone-preroll-theme-music/`](2026-11-29-phone-preroll-theme-music/).

## What changed

- **Pre-roll videos.** A film started from its beginning plays Arc's pre-rolls first
  (`GET /items/{id}/preroll`, set up in the web's Settings), each with **Skip**.
  - They follow the same rules as on the TV and the web: no pre-rolls when resuming, in Watch
    Together, or when playing on to the next title. On the phone, there are none for a download
    either.
  - If the list doesn't arrive within 3 seconds, or a clip won't play, the film starts anyway.
  - Back leaves the player.
  - The phone's Skip sits where Skip Intro does, at the bottom right. It has a dark see-through
    fill and white text, so it can be read over any clip.
  - The screen turns sideways once, for the first pre-roll, and stays that way into the film.
    Before, the player turned it. Now the navigation host does it around both the pre-rolls and
    the film, so the screen doesn't turn back between them.
- **Theme music.** A film's or show's theme tune plays quietly on its title page, fading in, once
  per visit. It fades out when you leave the page or anything else plays. This is the same code
  the TV uses (`ThemeMusicEffect` in `core`).
  - **Settings → Playback → Theme Music** turns it on or off for the profile (`theme_music`), as
    on the TV and the web. A change made on another device is followed through live updates.
- **Shared code.** The pre-roll gate moved from `tv` to `core` (`ui/player/Preroll.kt`), along
  with the rule for when pre-rolls play (`prerollFor`). Each interface now supplies only its own
  Skip button: `TvPrerollSkip` (focused, as before) and `PhonePrerollSkip`. The TV behaves as
  before.

## Decisions

- **The pre-roll Skip has a dark see-through fill**, unlike the phone's Skip Intro, which is
  plain outlined. A clip can be bright from its first frame, and the outlined style was hard to
  read in the screenshot. This matches the TV's unfocused Skip.
  - *Alternative:* the same outlined button as Skip Intro.
  - Skip Intro may want the same fill. I've left it alone here.
- **Theme Music sits under Playback in Settings**, beside the profile's other switches. The TV
  has it in the same place.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`: passed. core ran 229 tests
  (2 skipped), tv 134 (12 skipped: the opt-in live tests) and mobile 53.
- New screenshot: phone-player-preroll (landscape; the video itself isn't drawn in the test).
  phone-settings now shows the Theme Music switch. I looked at both.
- **Not tried:**
  - a phone or emulator, so no pre-roll has played and no theme tune has been heard;
  - the TV after the move (it still compiles and its tests pass, but no TV run);
  - `LiveServerTest` (no API change: both features use calls the TV already makes).

## Logging

Nothing new. The shared pre-roll gate keeps the TV's lines (tag `Arc`):
- **Info:** how many pre-rolls play before the film.
- **Warn:** the list didn't load, it didn't arrive in time, or a clip failed to play.
- **Debug:** a clip was skipped.

Theme music logs only a debug line when a tune won't play. No URLs are logged.
