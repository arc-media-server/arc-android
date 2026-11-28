# Watch Together: the lobby stays until someone presses Play

A Watch Together room made from a resume point (a film stopped at 1:03:21, say) starts paused
at that point. The app used to treat any position past 0 as "the room has started", so the lobby
closed at once and the room went straight to a paused player.

## What changed

- The app reads the room's `started` field (arc-media-server#487, in the v1 contract). The lobby,
  on the TV and the phone, now stays open until someone presses Play, wherever the room starts.
- Older servers don't send `started`. With them the app keeps the old rule: a room that isn't
  paused, or is past 0, counts as started. This is what the server's
  `docs/WATCH-TOGETHER-API.md` asks clients to do.
- The change is in `core` (`RoomSync.startedOnce` and `WatchRoom.started`). Both interfaces use
  it through `rememberInLobby`, so neither screen changed.

## Decisions

None. This follows the server's documented behaviour.

## Checks

- `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`: passed. core ran 214 tests
  (2 skipped), tv 134 (12 skipped: the opt-in live tests) and mobile 46.
- New unit test: a room paused at 1:03:21 with `started: false` keeps the lobby, and with
  `started: true` it doesn't. A room paused at 0 after it has played counts as started. Decoding
  with and without the field is also tested.
- No screenshots: no screen changed.
- **Not tried:**
  - a real room against a scratch Arc (`LiveServerTest` doesn't cover Watch Together);
  - a TV, phone or emulator.

## Logging

Nothing new. This only changes when the lobby is shown.
