# Phone and tablet: the player's menus, picture-in-picture, Rate and Play Version

The third step of the phone and tablet interface (after #87 and #88). The phone's player gets
the TV's menus, keeps playing in a small window when you leave the app, and a title page's
More menu gains Rate and Play Version.

## What changed

- **The player's settings.** A new settings button sits next to the captions button at the top
  of the phone's player. It opens **Playback** as a bottom sheet with the TV's rows:
  - Zoom Mode;
  - Speed;
  - Quality;
  - Version (when the title has more than one);
  - Chapters (when it has any);
  - Playback info.

  Each row opens its own list in the same sheet, with a back arrow at the top. Choosing
  something closes the sheet. Zoom Mode changes where it is, as on the TV.
- **Quality** lists Automatic (with what it's playing at now, once it has stepped down),
  Original, then the lower qualities. It also shows the TV's notes about Automatic and the
  server's limit for remote streams.
- **Speed** lists 0.5× to 2×.
- **Chapters** lists every chapter with its start time and ticks the one playing now. On the
  TV, chapters are a tab of the controls.
- **Playback info** shows the TV's information: how the file is being sent and why, then
  video, dynamic range, audio, decoders, bitrate, download speed, buffer and dropped frames.
- **Audio and subtitles.** The captions button opens the same sheet with Audio (when there's a
  choice) above Subtitles. Subtitles now follow the TV's rules:
  - picture subtitles are offered only when Arc can burn them in;
  - text subtitles have **Subtitle Timing**, which moves them 0.5 s earlier or later or resets
    them. Timing stays open while you nudge, so you can match the line by eye;
  - picture subtitles say why their timing can't be changed.
- **Picture-in-picture.** Leaving the app while a video is playing (Home, or swiping up)
  carries it on in a small window. The window is the video's shape and has a Play/Pause button.
  - Leaving while the video is paused still just pauses it, as before.
  - Closing the small window stops the video.
  - Android 12 and later go into the small window as the app leaves. Android 8 to 11 go in when
    Android says you're leaving.
  - The controls, Skip Intro and Up Next are hidden while the video is in the small window.
    Up Next's countdown still runs.
- **Rate and Play Version on a title page.** The page's More sheet now has:
  - **Rate…**, which shows your stars, opens the TV's half-star list and Clear Rating. Your
    rating is saved through the title page, so the page shows it at once.
  - **Play Version…**, for a film with more than one version. It lists each version by edition,
    else resolution, with HDR, codec and size, and plays the one you choose.
- **"This TV" in shared messages.** Some messages the phone shares with the TV said "this TV".
  They now say "this device" on a phone or tablet; the TV's wording is unchanged:
  - can't reach the server;
  - how the file is being sent;
  - the device's line in Playback info.
- **Shared with the TV (no change to how the TV looks or behaves):**
  - `playerMenuContent` builds each player menu: its heading, the note under it, and its
    choices. The TV's floating panel (`PlayerMenuPanel`) and the phone's sheet both draw it,
    so they can't drift apart. Before this change, the code was inside the TV's panel.
  - `versionLabel` names a version for both the TV's and the phone's Play Version lists.
  - `thisDevice()` and `onTv()` give the right word for the device.

## Decisions

- **Two buttons in the player, captions and settings.** Plex's phone app and YouTube put tracks
  and playback settings behind separate buttons at the top. The
  TV shows them as one row of buttons along the bottom, which needs a remote's focus.
  The alternative was one ⋯ menu holding everything; that would add a step for subtitles,
  the choice people change most.
- **Speed is a list on the phone.** On the TV, pressing Speed in Playback moves to the next
  speed, which suits a remote. With a touch screen, a list is quicker and shows every choice.
  The TV is unchanged.
- **Chapters are in Playback on the phone.** On the TV they're a tab of the controls with
  thumbnails. A phone has no room for that tab row, so Chapters is a row in Playback with a
  list of names and times.
- **Picture-in-picture only while playing**, as Plex, YouTube and Netflix on Android do. A
  paused video has nothing to watch in a small window. There's no setting to turn it off. Android
  itself can turn it off for Arc (Settings → Apps → Special app access → Picture-in-picture).
- **No background audio.** When the small window is closed, or you leave while paused, the
  video stops as it did before. Plex has background audio for music, not for video; it can be
  a later step if wanted.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`: passed. 384 tests, 14
  skipped, 0 failures.
- New unit test `PipRatioTest`: the small window takes the video's shape. It is 16:9 until the
  video's size is known, and stays within Android's 2.39:1 limit either way.
- New Roborazzi screenshots (`2026-11-28-phone-player-menus/`):
  - the player with its new settings button;
  - Playback, audio and subtitles, Quality, Speed, Chapters, Subtitle Timing and Playback info;
  - a title page's More with Play Version and Rate, the rating list and the version list.

  Robolectric can't capture a bottom sheet's own window, so these screenshots draw the sheet's
  contents in a stand-in sheet. The player's sheets are capped at Material's sideways width
  (640 dp) and cut at the bottom, where the real sheet scrolls.
- TV before and after: all 93 TV screenshots were recorded from the commit before this change
  and from this branch, and compared pixel by pixel. 90 are identical, including the TV's
  player menus. The other 3 differ only in the sidebar's clock, which shows the time each run
  was recorded.
- **Nothing was tried on a phone, tablet or emulator.** None of these have been seen working:
  - picture-in-picture: going in, its Play/Pause button, the window's shape, closing it, or
    Android 8–11's way in;
  - Back inside the player's sheet;
  - Play Version starting the chosen file.

## Logging

- A failure to start picture-in-picture on Android 8–11 is a warning with the exception's type
  only. On Android 12 and later, Android starts the window itself and reports nothing to Arc.
- Choosing a quality, version, speed, track or subtitle timing logs what the TV's player
  already logs, through the shared view model.
- Titles, file names, paths and URLs are never logged.
