# Phone and tablet: play on a Chromecast

The phone and tablet player can now send what it's playing to a Chromecast, as the web player
does. Screenshots: [`2026-11-29-phone-chromecast/`](2026-11-29-phone-chromecast/).

## What changed

- **A Cast button in the player** (top right, before the tracks and settings).
  - It shows while there's a Chromecast on the network. It doesn't show in Watch Together, for a
    download, or on a phone without Google Play services.
  - It opens a list of Chromecasts. Picking one connects to it, and the title moves there.
  - If a Chromecast is already connected when the player opens (from an earlier cast, or from
    Android's own cast controls), the title plays on it straight away.
- **The phone becomes a remote.** While casting, the player shows:
  - "Playing on (device)" (or "Connecting…");
  - the title, and for an episode "S1 · E4 · Pilot";
  - a slider with the time, back 10 seconds, play or pause, forward 10 seconds;
  - **Stop Casting**.
  These are the web's cast controls, in the same order.
- **What the Chromecast plays** follows the web's `Cast.tsx`:
  - Arc's playback decision with what Chromecasts play. The original is tried first. If the
    device refuses it, or stops with an error before it has played, Arc is asked again for
    H.264 or VP9 up to 1080p, and the screen says Arc is converting. Each device's result is
    remembered on the phone, by its name.
  - The stream and the subtitle file go to the device as cast links (`POST /api/v1/cast`), so it
    never gets the phone's token.
  - The same version, sound track and subtitles as on the phone. Text subtitles are sent as
    WebVTT with the phone's timing adjustment, and the Chromecast draws them. A picture
    subtitle stays burned into the stream.
  - Progress is saved every 10 seconds, and a converted stream is kept alive.
  - Seeking moves a direct stream on the device. A converted stream is started again at the new
    point.
- **Coming back.** Stop Casting, or the Chromecast disconnecting, plays the title on the phone
  again from where the Chromecast got to. Closing the player stops casting too, as on the web.
- **Errors:**
  - If Arc only accepts connections from its own computer, the screen says to turn on
    **Allow other devices** in Arc's Settings > Network.
  - The device refusing a stream shows its code, with **Retry Casting**.
- **Shared code.**
  - The rules (caps, clock offsets, the subtitle path, seek limits) are in `core`
    (`playback/CastPlan`). The cast link call is `ArcApi.castLink`.
  - The hand-over is `PlayerViewModel.castHandOff` / `castReturned`. While casting, the phone's
    own player is stopped, lets Arc's stream go, and doesn't save progress; the Chromecast's
    progress is saved instead.
  - The Cast SDK parts are in `mobile` (`MobileCast.kt`, `MobileCastRemote.kt`).
- **Licence.** Google's Cast SDK (part of Google Play services) isn't open source.
  `LICENSE-EXCEPTION.md` adds a permission under section 7 of the AGPL to link with it, as
  arc-apple's does for the App Store. The README mentions it.

## Decisions

- **One app with Google's Cast SDK, with a licence permission** (owner's choice in this
  session). The alternative was a separate build without casting for F-Droid. Without Google
  Play services the Cast button simply never shows.
- **Cast from the player, as the web does.** Plex for Android also has a cast button on its
  screens outside the player, which picks a device for everything that plays next.
  - *Alternative:* a Cast button in the top bar of every screen. That could be added later on
    top of this.
- **Google's Default Media Receiver**, as the web uses. Arc has no receiver app of its own, so
  the Chromecast shows its standard player screen.
- **The phone's screen is the remote** while casting, rather than a mini-controller and the
  rest of the app. This keeps the hand-over simple: Back closes the player and stops casting,
  as on the web.
  - Plex keeps playing on the Chromecast after you leave its player. That needs a mini player
    across the app; not done here.
- **The Chromecast's quality is remembered on the phone**, by the device's name, as the web
  remembers it in the browser.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`: passed. core ran 234 tests
  (2 skipped), tv 134 (12 skipped: the opt-in live tests) and mobile 56.
- New unit tests:
  - `CastPlanTest`: the two sets of caps, clock offsets for direct and converted streams, the
    subtitle path with its timing, and seek limits.
  - `ArcApiTest`: `castLink` posts Arc's own path to `/api/v1/cast` and reads `local_only`.
- New screenshots, all looked at:
  - phone-cast-remote (playing, after falling back to a converted stream);
  - phone-cast-remote-problem (Arc only reachable from its own computer). The first version
    pushed Stop Casting off a sideways phone; Retry Casting now sits beside it, and the icon
    gives way to the error;
  - phone-cast-picker;
  - phone-player now shows the Cast button.
- The app builds with the Cast SDK (23.0.0) and MediaRouter (1.9.0), and the merged manifest has
  the options provider.
- **Not tried:**
  - a real phone or a Chromecast, so nothing has been cast and no fallback, subtitle, seek,
    disconnect or notification has been seen;
  - `LiveServerTest` against a scratch Arc (it doesn't cover the new call, `POST /cast`).

## Limits

- Casting starts from the player only; there is no mini player while casting elsewhere in the
  app.
- No casting in Watch Together, or of a download (it is on the phone, not on Arc).
- Pre-rolls aren't cast: they play on the phone before the film, and the film then goes to the
  Chromecast.
- Speed, chapters, audio or subtitle changes aren't available while casting. Stop Casting,
  change them, and cast again.

## Logging

Tag `Arc`, `casting:` lines:
- **Info:** unavailable on this device (no Google Play services), connecting, handed over,
  playing on the Chromecast (direct or converted, and at which quality), falling back to a
  converted stream, stopped, disconnected, closed the player, back on this device.
- **Warn:** couldn't connect (the SDK's code), and couldn't play (the device's code or the
  error's type).
- **Debug:** saving progress failed.

Lines never include cast links, URLs, tokens, titles or device names.
