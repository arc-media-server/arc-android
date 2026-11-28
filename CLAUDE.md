# Arc for Android: notes for AI agents

The Android client for Arc Media Server: one app (`org.arcmediaserver.android`) with a TV interface
(Android TV / Google TV, built first) and later a phone/tablet one, sharing the API client, sign-in
and playback code. Read `README.md` (build, install, tests) and the to-do list, arc-android#2.

**Shared rules:** arc-media-server's `docs/AGENT-RULES.md` applies here (workflow, decisions, Arc's
design, API, logging). Read it at the start of a session: `../arc-media-server/docs/AGENT-RULES.md`
when the server is checked out beside this one, otherwise from GitHub. The essentials:

- Pull requests only: never push to main, never force push. Commits end with the Co-Authored-By
  trailer only, no session links. A change note per change in `docs/changes/`.
- Never point tests at the owner's server, data or keys. Never mark device, playback, HDR or
  passthrough checks done without evidence from a real TV or emulator.
- Only `/api/v1`; if it lacks something, an additive server PR, linked.

## This app

- **Checks before a PR:** `./gradlew assembleDebug testDebugUnitTest recordRoborazziDebug`, look at
  the screenshots, and run `LiveServerTest` against a scratch Arc when the change touches the API.
- **To-do list:** tick arc-android#2 items with the PR that did them; add what you find.
- **Feel:** native Google TV (Compose for TV, standard focus, Back always works), Plex for Android
  TV's behaviour first; the profile picker matches the web's. Colours live only in
  `ui/theme/Theme.kt` (logo #7fdccd -> #0b7d72).
- **Text:** every user-facing string in `core/src/main/res/values/strings.xml`.
- **Logging:** Android `Log` with tag `Arc`.
- **Modules:** `core` (shared: `data/` with the API client `ArcApi`, models, the session store with
  a Keystore-encrypted token and Home rows; `playback/`; `ui/` ViewModels, routes, menu logic,
  `theme/`, `components/`; `res/`), `tv` (TV screens, `ArcNavHost`), `mobile` (phone screens,
  `MobileNavHost`), `app` (MainActivity, manifest, signing), `testing` (screenshot fixtures). Logic
  both interfaces need goes in `core`, never copied. Tests in each module's `src/test/` (Roborazzi
  shots in `tv`/`mobile`, opt-in `LiveServerTest` in `core`); `tools/setup-sdk.sh` (SDK on Linux).
