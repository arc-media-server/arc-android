# Watch Together on the phone and tablet

## What changed

The phone and tablet interface now has Watch Together, with the same rooms, invitations and codes
as the TV and the web:

- **Home:** the Watch Together row appears under Continue Watching, as it does on the TV. Tapping
  a room opens a sheet with Join (or Return) and Decline (or Cancel for the host), plus who is
  there and who is invited. When the server and profile have Watch Together, a people button in
  the top bar opens **Join with a Code**.
- **Card and title menus:** Watch Together is in both, as on the TV. It opens a sheet for choosing
  people, where someone who can't watch the title can't be ticked. Done makes the room and offers
  Join Now or Not Now; Use a Code Instead starts a room straight away. A show's room starts on the
  episode its Play button would start.
- **Player:**
  - The lobby shows until the room first plays. The host gets Start, Invite People…, Get a New
    Code and Cancel; a guest sees "Waiting for Sam to start…" and Leave. When the phone is
    sideways, who's here sits beside the code and the buttons so everything fits.
  - Notes appear at the top: "Waiting for Alex… 7s", "Paused by Jo", that the title isn't
    available, and that the room ended.
  - A people button in the controls opens the Watch Together menu: who's here, the code, Invite
    People…, Get a New Code, Leave and End for Everyone. The same menu is also first in the
    Playback sheet.
  - Play, pause, seeking (including double-tap) and the picture-in-picture Play/Pause all go to
    the room.
  - Up Next moves the whole room on.
- **Shared code:** the TV's invite, join, room-note and lobby logic moved to `core`
  (`ui/together/TogetherFlows.kt`: `rememberInviteFlow`, `rememberJoinFlow`, `rememberRoomNotice`,
  `waitingText`, `rememberInLobby`, `roomLines`, `FollowWatchTogether`), so both interfaces draw
  the same flows. The TV looks and behaves as before.
- **Wording:** a room's menu said "Sam are here" when only one person was there. It now says "Sam
  is here", as the web does (a plural string), on the TV as well.

## Decisions

- **Leaving the app while in a room leaves the room.** This applies on the phone only, and not
  when the app goes into the small picture-in-picture window. The room is driven by everyone's
  players, so a phone left in a pocket shouldn't pause the others or hold them up waiting. The
  room stays on Home, so Return gets back in. Locking the screen counts as leaving. Plex's Watch
  Together also drops a phone that leaves the app. The alternative was keeping the room on and
  playing in the background, which would be background audio, and that was left out (owner,
  28 November).
- **Join with a Code is a people button in Home's top bar,** shown only when Watch Together is
  available. The web has it in the profile menu, but on the phone the profile button opens
  Settings, and a one-tap button next to it is easier to find. The alternative was a row in
  Settings.
- **Pre-roll videos** before a film are still not on the phone. They come with theme music in the
  next PR.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug` passes: core 213 tests (2 skipped), tv 134 (12 skipped, the opt-in live tests), mobile 46 (9 new screenshots).
- I looked at the new phone screenshots, in [`2026-11-28-phone-watch-together/`](2026-11-28-phone-watch-together/):
  - Home with the Watch Together row;
  - the room, join, invite and room-made sheets;
  - the host's and guest's lobbies (sideways);
  - the waiting note;
  - the player's Watch Together menu.
- TV screenshots are unchanged apart from the sidebar clock.
- Not tried: a real room between a phone and another device, a phone or emulator, or
  picture-in-picture in a room.

## Logging

Nothing new. Rooms, invites, joining and leaving already log through `Together` (tag `Arc`), and
the phone uses the same calls. No codes, tokens or addresses are logged.
