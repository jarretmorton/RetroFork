# RetroFork

<img width="120" height="120" alt="RetroFork icon" src="docs/icon-rounded.png"/>

**Retro games with over screen control**

A personal Android emulator built on a phone for use with clip-on controllers.

RetroFork is a fork of [Lemuroid](https://github.com/Swordfish90/Lemuroid), a libretro frontend for
Android. It exists because the app I wanted didn't exist — Lemuroid was about 90% of it,
and the missing 10% was specific enough that no store listing was going to cover it: save sync to
OneDrive or GitHub without Google Play services, emulator files somewhere I could actually see them, complete
remapping of a clip-on gamepad, and a picture that gets out of the way of a gamepad that sits on the screen.

It is a personal build. It is not affiliated with the Lemuroid project and not on any store. The
latest build is an APK on the [releases page](../../releases/tag/latest).

<p>
  <img src="docs/screenshots/library.png" width="240" alt="The library in the dark theme, with badges for saves on the covers">
  <img src="docs/screenshots/search.png" width="240" alt="Searching the library with the app's own keyboard above the clip-on controller">
  <img src="docs/screenshots/save-history.png" width="240" alt="Save history: two state slots and four in-game saves, with play, restore and delete">
</p>

<sub>The pictures on this page are the app's own screens with made-up games. The controller and the game scenes are drawings.</sub>

---

## Built entirely from a phone

Every line of this fork was written from a phone, by prompt. There was no computer involved at any
point — not for editing, not for compiling, not for testing (only for final tweaking of this repo).

That constraint is not a novelty; it shaped the architecture:

| Constraint | Consequence in the code |
|---|---|
| No `adb`, ever | An on-device diagnostics pipeline — rotating file log, crash handler, and a share button — replaces logcat. A bug report is a file share. |
| No local Android SDK | Logic that matters is extracted into pure Kotlin with no Android imports, specifically so it unit-tests on the JVM. Lemuroid shipped zero tests; this fork has 221. |
| CI is the only compiler | GitHub Actions builds every push and republishes a rolling `latest` pre-release, so the phone has a stable tap-to-install link. |
| Sessions are ephemeral | All project state lives in the repo — [`PLAN.md`](PLAN.md) for the plan, [`docs/status.md`](docs/status.md) for everything learned. |
| A test cycle costs ~5 minutes | Work is batched, self-verified in CI, and device testing happens at deliberate checkpoints rather than continuously. |

The feedback loop is slow enough that guessing is expensive, so the project leans hard on things
that can be settled without a build: pure functions, unit tests, and written-down reasoning.

## Why this hardware

The project was chosen because it sits across software *and* hardware. It is tailored to the
**GameSir Pocket Taco** — a controller that clips onto the phone and turns it into a handheld.
https://gamesir.com/products/gamesir-pocket-taco

Three physical facts about that controller account for a large share of the code:

**It covers the bottom of the screen.** Not the app's business, normally — but a phone with plastic
over its lower third is a phone whose navigation bar cannot normally be reached. RetroFork reserves an inset
across the entire app whenever a clip-on pad is attached, adjustable from a slider, applied to the
library, every settings page, dialogs, modal sheets, the in-game menu, and the emulator viewport.
It also locks the app to portrait while the pad is on, because there is no landscape posture for a
controller gripping the bottom edge.

**It has no analog sticks.** Six systems — N64, PSX (DualShock), PSP, DS, DOS, 3DS — expect one.
Rather than synthesising a stick, a per-game `dpadDrivesLeftStick` flag reuses the merged D-pad path
that 21 other systems already run through, giving a stick-less pad full-deflection analog input from
its hat. Individual buttons can also be bound to `ANALOG_LEFT_*` targets for finer control.

**Its triggers are axes, not buttons.** L2 and R2 each emit a key code *and* two axes, and the axis
path reached the emulator without passing through any remapping — so a global shoulder swap made L1
and L2 do the same thing. Both paths now resolve through one function, in one order.

The pad was characterised rather than assumed: an in-app **controller probe** screen captures every
key code, scan code and axis excursion to a shareable JSON file. That capture
([`docs/taco-buttons.json`](docs/taco-buttons.json)) is what the input layer is built against.

---

## What the fork adds

### A repositionable viewport

The answer to the controller sitting over the screen. Three presets plus height and nudge sliders, saved
per game *and* globally.

The rectangle itself is one Lemuroid already had and drove from its layout; RetroFork makes it
something a game can override.

<p>
  <img src="docs/screenshots/viewport.png" width="240" alt="The Screen position page in the game's menu, with three presets and two sliders">
  <img src="docs/screenshots/inset.png" width="240" alt="The clip-on controller screen inset slider in Settings">
</p>

### A library made for the controller

With a pad attached, most of the app can be used without reaching for the screen:

| Button | In the library and Settings |
|---|---|
| D-pad | Moves between games and buttons. The game you are on grows, and Left and Right stop at the ends of a row |
| A | Opens what is highlighted |
| B | Goes back a page, or closes the search. It never leaves the app |
| Home | Opens Settings, and closes it again |

**Search** is the magnifying glass beside the library's first heading. It opens into a bar, and the
covers narrow as you type.

**A keyboard above the controller.** Android's own keyboard opens at the bottom of the screen, behind
a clip-on pad, and no app can move it. So with one attached, the search shows a keyboard of
RetroFork's own just above it: the D-pad moves, A types, X deletes a letter, B closes the search, and
Done leaves the results. Without a clip-on pad, Android's keyboard is used.

### OneDrive save sync, without Play services

Lemuroid builds in two flavours: a "free" one with no Google dependencies, whose sync is a no-op
stub, and a "play" one that syncs to Google Drive through Google Play services. RetroFork adds a
third option that keeps the free flavour free.

- **Hand-rolled OAuth2 + PKCE**, not MSAL. Microsoft's own library pulls in
  `play-services-fido` and `credentials-play-services-auth` as non-optional runtime dependencies,
  which would have defeated the entire point of building on the free flavour. A Custom Tab and
  OkHttp cover it in a fraction of the weight, and unit-test against MockWebServer.
- Refresh-token rotation is handled, because Microsoft issues a replacement on every exchange and
  dropping it means a silent sign-out days later.
- Simple `PUT` below 4 MB, resumable chunked upload above it.
- **Every upload stamps `fileSystemInfo.lastModifiedDateTime` to the local mtime.** Without it the
  remote copy is permanently newer than the local one and the two sides ping-pong forever. There is
  a test asserting exactly that PATCH.
- The remote layout mirrors the local one at `/Emulation/{saves,states,configs}`, so the OneDrive
  copy is browsable rather than buried in an app-data folder.

### GitHub save sync, with every earlier save

In-game saves, manual states and button layouts can sync through a private GitHub repo instead of OneDrive, chosen
under Settings, Save sync. One of the two is in use at a time.

<p>
  <img src="docs/screenshots/save-sync.png" width="240" alt="The Save sync page, set to GitHub and up to date">
</p>

- **Every in-game save is kept.** Long-press a game and open Save history to restore an earlier one,
  or delete those you no longer want to see there. Deleting hides a save in the app; the repo's git
  history still holds it.
- **Play from a save.** The play button there starts the game from the in-game save in use, or straight
  from a state slot.
- **It syncs by itself** when the app opens and each time you leave a game, on any connection.
- **Two devices, no lost progress.** Files are compared by content with what both sides last agreed
  on. If both changed, the later save is used and the other stays in the history.
- **A token for one repo.** It takes a fine-grained token with Contents: Read and write, keeps it
  encrypted on the device, and refuses a public repo. The page has the steps, and the app warns a
  week before the token expires.
- **Manual states too**, the latest of all four slots, unless you switch them off. They have a
  branch of their own without history, and Save history can delete one everywhere. The automatic state stays on the device.
- **Saves show in the library.** A badge on the cover has a disk for an in-game save, and a bookmark
  with the number of slots in use. Many games write a save file when they first start, so the disk
  means there is a file, not that there is progress in it.

To set it up:

1. Make a **private** repo on GitHub for the saves. It can be empty.
2. In RetroFork, open Settings, Save sync, and choose GitHub.
3. Follow "How to make a token" there, and paste the token on that page only.
4. Fill in the repository as `Owner/name`, the branch (almost always `main`) and a name for the
   device, then tap Test connection and Save.

In that repo, in-game saves and button layouts are on the branch you chose, and the state slots are on
a second one, such as `main-states`. **Don't delete that second branch:** it is the slots' copy on
GitHub.

### A file tree you can actually see

Saves, states, configs and logs live in a user-visible `Emulation/` tree beside the ROMs, keyed by
system:

```
Emulation/
  roms/<system>/Game.ext
  saves/<system>/Game.srm
  states/<system>/Game.state
  configs/<system>/Game.remap.json
  logs/retrofork.log
```

Lemuroid stores saves flat and states by *core name* — which can be confusing, since one core can serve two
systems. A one-shot migration moves an existing install into the new layout, copying and
size-verifying before deleting so an interrupted run loses nothing, with anything unmatched parked
in `_unsorted/`.

Without All Files access the same tree is built inside app-private storage, so the app still functions without
this permission.

### Per-game controller remapping

Every button is bindable, per game, to controller buttons, synthetic analog deflection, or app
actions (open menu, quick save, quick load, quit). Bindings are stored as JSON:

```json
{
  "version": 1,
  "bindings": { "KEYCODE_BUTTON_MODE": "ACTION_OPEN_MENU" },
  "dpadDrivesLeftStick": true
}
```

The design principle is that **the file is the source of truth, not a cache of app state** — a
hand-edited config takes effect on the next resume, with no app involvement. Configs are partial:
absence inherits the device default, and `UNBOUND` is a distinct, deliberate "this button does
nothing". Writes are atomic, because these files are a sync target and a truncated config is
indistinguishable from a remap that never saved. Parse failures are reported rather than thrown, so
a stray comma cannot stop a game from launching.

Settings that describe the *hardware* rather than a game — the D-pad and shoulder swaps — are global,
and each game stores only its disagreement with them. Turning a global switch off therefore undoes it
everywhere, while a game that deliberately differs keeps its answer.

<p>
  <img src="docs/screenshots/swaps.png" width="240" alt="The Controller buttons page in the game's menu, starting with the quick swaps">
  <img src="docs/screenshots/buttons.png" width="240" alt="The same page further down. A dot marks a button this game changed">
</p>

### On-device diagnostics

Because there is no `adb`:

- `RetroForkLogger` is a `Timber.Tree`, so every pre-existing log call in every module lands in
  `Emulation/logs/retrofork.log` with no call-site changes. 1 MB cap, one generation kept, single
  background writer so it never blocks the emulator.
- `RetroForkCrashHandler` writes `crash-<timestamp>.txt` with build number and device, then defers
  to the previous handler. Installed in **both** the main and the `:game` process.
- **Settings → Diagnostics** shows the log tail with Copy and Share, plus a storage report naming
  the resolved root and whether it is visible in the Files app.

### An identity of its own

The app was rebranded past the name. The icon is a portrait handheld — amber screen, D-pad and face
button below, a git-fork glyph moulded faintly into the screen — in light and dark variants
switchable at runtime via `activity-alias`.

The app then takes the icon's design language literally: the library's background is the icon's own
screen gradient, a page's bottom edge continues it under the system's own bar, the fork
mark sits behind the library at the same relative size it occupies on the icon, and the splash icon
grows until its fork matches the library's and dissolves into it. Missing cover art draws the same
amber screen rather than the randomly-coloured placeholder it replaced.

Settings, Appearance offers Light, Dark and System.

<p>
  <img src="docs/screenshots/library-light.png" width="240" alt="The library in the light theme">
  <img src="docs/screenshots/library.png" width="240" alt="The library in the dark theme">
</p>

---

## Status

Eight of nine device gates have passed on real hardware. The app is in daily use.

| Phase | Scope | State |
|---|---|---|
| 0 | Import, rebrand, CI pipeline | Complete |
| 1 | `Emulation/` tree, diagnostics | Complete |
| 2 | OneDrive sync | Complete |
| 3 | Pocket Taco input and remapping | Complete |
| 4 | Configurable viewport, clip-on inset | Complete |
| 5 | Hardening and final regression pass | In progress |

Added since, outside those phases: GitHub save sync with Save history, saves shown on the covers,
library search, and the keyboard for a clip-on pad.

Known gaps, deliberately recorded rather than hidden:

- **Full controller navigation of the app** is partial. The D-pad, A, B and Home work across the
  library, search and Settings, but not every surface can be reached yet.
- **Analog triggers cannot be used as the source of a binding** — the assign-by-pressing screen
  listens for key events, not motion. Binding another button *to* `RETRO_L2` works.
- **The CI emulator smoke test does not work.** Three configurations, three timeouts. The obvious
  explanation (no KVM) was measured false; the real cause is undiagnosed and nothing depends on it.

[`docs/status.md`](docs/status.md) is the long-form record — including the attempts that failed and
the reasoning that turned out to be wrong.

---

## Building

CI is the builder: a push to `main` publishes the APK, and a pull request is compiled, tested and
linted without publishing anything. The same commands run anywhere with JDK 17 and the Android SDK:

```
./gradlew assembleFreeDynamicDebug    # debug APK
./gradlew assembleFreeDynamicRelease  # R8-minified release APK
./gradlew test                        # JVM unit tests
./gradlew ktlintCheck
```

- **Variant:** `freeDynamic` — no Play services, and emulator cores are downloaded on demand rather
  than bundled, keeping the install at ~32 MB instead of several hundred.
- **Targets:** minSdk 23, compile/target SDK 35, ABIs `arm64-v8a` and `x86_64`.
- **Version:** `0.<build number>`, stamped by CI and shown in the app so the installed build can
  always be identified. Tapping the icon, name or version opens the latest release, to compare.
- **Signing:** debug and release share one signing config and one `applicationId`, so they install
  over each other without wiping data.

`lemuroid-cores` is a submodule of Lemuroid's prebuilt emulator cores — never modified, never
vendored. Clone with `--recursive`.

## Layout

| Module | Contents |
|---|---|
| `lemuroid-app` | UI, input wiring, game and menu activities, controller probe |
| `lemuroid-app-ext-free` | OneDrive auth, Graph client, sync planner |
| `lemuroid-app-ext-play` | Lemuroid's Play-services variant — reference only, untouched |
| `lemuroid-touchinput` | On-screen controls |
| `retrograde-app-shared` | GitHub sync, storage, diagnostics, remap model and resolver, viewport maths |
| `retrograde-util` | Small shared utilities |
| `lemuroid-cores` | Prebuilt libretro cores (submodule) |

Kotlin package names remain `com.swordfish.lemuroid` throughout. Only the `applicationId` changed —
renaming a thousand files' packages would buy nothing, and would make it painful to pull in
Lemuroid's own later changes.

---

## Attribution and licence

RetroFork is a fork of **[Lemuroid](https://github.com/Swordfish90/Lemuroid)** by Swordfish90,
licensed under **GPL-3.0**. This fork is likewise GPL-3.0; see [`COPYING`](COPYING).

Lemuroid is excellent, and everything that makes this app work as an emulator — the libretro
integration, the scanning and metadata pipeline, the touch controls, the core management — is its
work, not mine. What is here is a personal set of modifications for my personal use.

**Lemuroid is the one to install if you want an emulator for your Android device:**
[F-Droid](https://f-droid.org/packages/com.swordfish.lemuroid/) ·
[Google Play](https://play.google.com/store/apps/details?id=com.swordfish.lemuroid). It also
accepts translation contributions at
[crowdin.com/project/lemuroid](https://crowdin.com/project/lemuroid).

Not affiliated with the Lemuroid project. Not on any store.
