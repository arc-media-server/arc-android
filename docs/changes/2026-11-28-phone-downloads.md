# Phone and tablet: downloads

The phone and tablet can now download films and episodes from Arc and play them with no
connection. This uses Arc's downloads API (`docs/DOWNLOADS-OFFLINE-API.md` in arc-media-server),
including the quality presets (arc-media-server#546) and how far along Arc is with preparing a
download (arc-media-server#547). Screenshots: [`2026-11-28-phone-downloads/`](2026-11-28-phone-downloads/).

## What changed

- **Download from a title page.**
  - A film's or an episode's page has a **Download** button in its action row.
    - While the download runs, the button shows a progress ring and the percentage.
    - When it finishes, the button shows a tick and reads Downloaded.
    - Tapping it then opens a sheet: Pause or Resume, Retry, Delete Download, Go to Downloads.
  - A show's page has **Download Season**, which downloads every available episode of the season
    shown. Each episode row also has its own download icon.
  - These appear only when the server allows downloads and the profile may download
    (`allow_downloads`).
- **Downloads screen.** It is reached from a download icon in Home's top bar, and from **Go to
  Downloads** on the "can't connect" screen when something is downloaded.
  (Since changed: the top bar's icon became a Downloads tab;
  `2026-11-29-phone-watchlist-downloads-tabs.md`.)
  - It lists this profile's downloads on this server, newest first. Each row shows its state:
    - waiting;
    - Arc preparing it, with a percentage when Arc reports one;
    - bytes downloaded, with a bar;
    - paused;
    - checking the file;
    - failed, with the reason;
    - done, with its size.
  - Each row has a ⋯ sheet with the same actions as the title page's.
  - The screen shows the free space on the device.
  - Tapping a finished download plays it from the file on this device.
- **Download Quality** (Settings → Downloads): Original (the default) or one of Arc's presets
  (1080p, 720p, 480p). Arc is asked for a smaller copy only when the file is bigger than the
  chosen preset: taller than the preset, or with a bitrate more than 1.25 times the preset's.
  Otherwise the original is downloaded.
- **How a download runs** (`core/.../downloads/`):
  1. Ask Arc for the download, with an idempotency key.
  2. Check its status until it's ready, backing off between checks.
  3. Read the manifest.
  4. Check there's room: the file plus 256 MB to spare.
  5. Fetch each file (the video, poster, backdrop, logo and caption files) into a `.part` file,
     resuming with Range requests.
  6. Check each file's size and SHA-256, then move it into place in one step.
  7. Mark the download as done and release Arc's record of it.

  Only one download is fetched at a time. Losing the connection makes it wait and carry on by
  itself. A record that Arc no longer has (404 or 409) is asked for again once.
- **Running in the background.** A foreground service (type dataSync) shows a notification
  with progress while downloads run, and stops when they're done. The app asks for notification
  permission on the first download (Android 13 and later).
- **Playing a download.**
  - The player plays the local file.
  - Audio and subtitles come from the tracks inside the file, plus any caption files that came
    with the download.
  - Quality is hidden, since there is nothing to stream.
  - Where you stopped and whether you finished are kept on the device. A download counts as
    watched at 90%.
- **Signing out** asks whether to delete this profile's downloads or keep them. Kept downloads
  are hidden until the same profile signs in on the same server again.
- The app now remembers which profile is signed in (`SessionStore.profileId`), so each download
  belongs to one server and one profile.

## Decisions

- **Original by default, presets only when smaller.** Plex's mobile apps also default to
  Original and let you pick a lower quality for downloads. Asking Arc for a smaller copy only
  when the file is actually bigger saves the server from converting files for nothing.
  - *Alternative:* always use the chosen preset. That converts files that are already small
    enough.
- **Download Quality is a setting on this device**, not on the profile. Plex keeps it in each
  app's own settings, and the right choice depends on the phone's storage.
- **Downloads live in the app's own storage** (`files/downloads/`). Other apps can't read them,
  and Android removes them when the app is uninstalled.
  - *Alternative:* an SD card or a folder the person chooses. Not done yet (see Limits).
- **Arc's record is released once the download is on the device.** The device keeps everything
  it needs to play the download. Holding Arc's record would only keep the server's copy and
  storage tied up.
- **Watch state is kept on the device** while it's offline, as the API asks. Nothing is synced
  back to Arc yet (see Limits).
- **Play on a title page still streams.** Downloads are played from the Downloads screen.
  - *Alternative:* Plex plays the downloaded copy from the title page when there is one. That
    is easy to add later.
- **Each retry uses a new idempotency key** (`key-1`, `key-2`…), so a retry really asks Arc
  again rather than replaying the failed answer.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`: passed after merging main (with
  Watch Together, #92). core ran 228 tests (2 skipped), tv 134 (12 skipped: the opt-in live tests)
  and mobile 52.
- New unit tests:
  - `AssetTransferTest` (8 tests):
    - a whole file;
    - resuming a partial file;
    - a 200 replacing the partial file;
    - a 206 that starts at the wrong byte;
    - a 416 when the whole file is already here;
    - a SHA-256 mismatch;
    - a short answer;
    - 429 (with Retry-After), 409 and 403 answers.
  - `DownloadsTest` (7 tests):
    - the whole flow, through to Available and releasing Arc's record;
    - asking twice keeps one download;
    - Arc failing to prepare it;
    - a 422 (not downloadable);
    - no room on the phone;
    - another profile's downloads are ignored;
    - Download Quality choosing a preset only when it is smaller.
  - Not covered by tests: pause and resume, retry, deleting on sign-out, and asking again after
    a 404.
- New screenshots, all looked at:
  - phone-downloads;
  - phone-downloads-empty;
  - phone-download-sheet;
  - phone-film-downloading;
  - phone-show-downloads;
  - phone-settings-downloads;
  - phone-home-top-bar: Home's top bar with Join with a Code, Downloads and the profile.
- The title page's action row now shares its width equally between the buttons, so a fourth
  button (Download) no longer breaks "More" across two lines. phone-show and tablet-show were
  checked after this change.
- The merged manifest has the foreground service and its permissions.
- **Not tried:**
  - a real phone or an emulator, so no real download, background run, notification, or offline
    playback has been seen;
  - `LiveServerTest` against a scratch Arc.

## Limits

- No offline progress sync: watching a download doesn't update Arc's resume point or watched
  state.
- Subtitles inside the file in ASS/SSA format are shown as plain text, without their styling.
- No Wi-Fi-only setting and no choice of storage (SD card).
- Android 15 limits how long a dataSync foreground service may run. When it reaches the limit,
  the service stops, and the download carries on the next time the app is open.
- Converted downloads depend on the server having an encoder. Without one, Arc answers 503 and
  the download waits.

## Logging

- `Arc` tag, `downloads:` lines at info:
  - queued (kind and quality);
  - Arc preparing;
  - ready on Arc (seconds);
  - on the device (MB and seconds);
  - deleted;
  - deleted on sign-out (count);
  - Arc no longer has one;
  - can't reach Arc (once per outage).
- At warn: a download failed (with its reason code), and the saved list couldn't be read.
- At debug: capabilities unavailable, and releasing Arc's record failed.
- Lines never include URLs, tokens, titles or file paths.
