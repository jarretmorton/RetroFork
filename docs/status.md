# RetroFork — Session Status

> Living state file. Read this and `PLAN.md` at the start of every session.
> Update and commit before every session ends.

**Last updated:** 2026-12-29

---

## Current phase

**Phases 0 through 4 are DONE.** Phase 0 minus the emulator smoke test, closed as accepted.

- **Phase 1** — `Emulation/` tree and diagnostics. Gate 3 PASS.
- **Phase 2** — OneDrive sync. Gate 5 PASS; saves, states and configs all converge against real
  Graph.
- **Phase 3** — Pocket Taco input and per-game remapping. Gate 7 PASS.
- **Phase 4** — configurable viewport and the app-wide clip-on inset. Gate 8 PASS (build 75).
  Backlog B2b was folded into it rather than treated as follow-on work.

**Gates 0 through 8 have all passed.**

**Phase 5 — hardening — is in progress.** 5.1 (sync overwrites named) and 5.2 (configs from a newer
build refused) are done. Outstanding: **5.3**, which reduces to installing the release APK over the
debug one and confirming sign-in and a remap still work — the signature premise PLAN.md gives for it
is void, see the Phase 5 section — and then **[HUMAN GATE 9]**, the regression matrix.

A large body of unplanned UI and identity work ran 2026-08-03 → 08-06 alongside this: the icon, the
amber design language, the splash handoff, the One Library restructure, and the controller-shaped
navigation bar. Sequencing decision stands — polish first, then 5.3, then Gate 9, so that what gets
certified is the shipping form of the app.

> **Note on this file.** Sections below are appended per topic and are not in date order. This
> block is the only summary; when it disagrees with a section further down, this block is the one
> that was updated last.

## Gate 6 outcome (2026-08-01, build 0.33) — PASS

Canonical capture: **`docs/taco-buttons.json`**, taken with the GameSir app at defaults.
`docs/taco-buttons-swapped.json` is an earlier run of the same sequence with
`Swap D-Pad with Left Joystick` and `Swap L1 and L2` on — kept because the diff is the clearest
evidence of what those toggles do. Read the native one for anything load-bearing.

### The Taco is a plain, standard Android gamepad

| Button | Key code | scanCode | Also emits |
|---|---|---|---|
| D-pad ↑↓ | — | — | `AXIS_HAT_Y` ∓1.0 |
| D-pad ←→ | — | — | `AXIS_HAT_X` ∓1.0 |
| A / B / X / Y | 96 / 97 / 99 / 100 | 304 / 305 / 307 / 308 | — |
| L1 | `BUTTON_L1` 102 | 310 | — (digital bumper) |
| L2 | `BUTTON_L2` 104 | 312 | `AXIS_LTRIGGER` + `AXIS_BRAKE` |
| R1 | `BUTTON_R1` 103 | 311 | — (digital bumper) |
| R2 | `BUTTON_R2` 105 | 313 | `AXIS_RTRIGGER` + `AXIS_GAS` |
| Select / Start | 109 / 108 | 314 / 315 | — |
| Home | `BUTTON_MODE` 110 | 316 | — |
| Menu | nothing | nothing | nothing |

Every scanCode is the standard Linux `BTN_*` value. Nothing here needs a device quirk:
`InputClassGamePad` already lists all ten key codes and already folds
`AXIS_LTRIGGER`/`AXIS_BRAKE`→L2 and `AXIS_RTRIGGER`→R2.

### 1. One InputDevice, and `descriptor` is the right key

`GameSir-Pocket 1`, vendor `13623` (0x3537), product `4402`, sources `gamepad|joystick|keyboard`.
Every event came from one descriptor — **no cross-descriptor merge is needed**. The other nine
devices in the capture are the phone's own.

The two runs make the keying choice concrete: `deviceId` changed **74 → 75** across the
reconnect while `descriptor` stayed `6d1abd6f295aa0f51168ff5c50da54a50563eaca`. Config keys off
`descriptor`.

### 2. The D-pad is a normal HAT — RESOLVED, no synthesis needed

Native presses produce `AXIS_HAT_X` / `AXIS_HAT_Y` at ±1.0. The earlier `AXIS_X`/`AXIS_Y`
reading was entirely `Swap D-Pad with Left Joystick`.

This closes the N64 worry. `sendSeparateMotionEvents` routes HAT→`MOTION_SOURCE_DPAD`, so the
D-pad works on the six `mergeDPADAndLeftStickEvents = false` configs (N64, PSX_DUALSHOCK, PSP,
DESMUME, DOS_AUTO, NINTENDO_3DS) as well as the 21 merged ones. **The `DPAD_FROM_LEFT_STICK`
synthesis floated earlier is not needed and must not be built.**

### 3. L1/R1 are digital, L2/R2 are analog triggers

Resolved by the native run. L1 and R1 emit a key code only. L2 and R2 emit a key code *plus*
two axes each — so one trigger pull produces three signals. Upstream already collapses those,
but **the per-game resolver must not bind `AXIS_LTRIGGER`, `AXIS_BRAKE` and `BUTTON_L2`
independently** or a single pull fires L2 three times.

Minor upstream gap, harmless today: `InputClassGamePad.AXES_MAP` maps `AXIS_THROTTLE` (19) but
the Taco sends `AXIS_GAS` (22). `AXIS_RTRIGGER` already covers R2, so nothing is lost.

The shoulder ordering is also the proof that the swap explanation was right — press order was
L1, L2, R1, R2 and the native capture records exactly that, where the swapped run recorded
L2 before L1.

### 4. Home is mappable, Menu is not

Unchanged under defaults, so no toggle was involved. Exactly one key after START:
`KEYCODE_BUTTON_MODE` (110), scanCode 316 — the standard guide button. It is **not**
`KEYCODE_HOME`, so the OS does not intercept it and it does not jump to the launcher.

- **Home → `ACTION_OPEN_MENU`.** The natural binding, and the one PLAN.md wanted for Menu.
- **Menu → nothing capturable.** No key, no axis, at the HID level. Exclude it from the remap UI
  with a note. No accessibility-service workaround, per the plan's scope guard.

### No analog sticks — CONFIRMED (photo, 2026-08-01)

Physical layout: D-pad, four face buttons, Start, Select, **M** and **H**, and L1/L2/R1/R2 along
the top edge. No sticks of any kind. `AXIS_X`, `AXIS_Y`, `AXIS_Z` and `AXIS_RZ` are advertised in
the HID descriptor but nothing on the pad can move them — which is also why the vendor app offers
`Swap D-Pad with Left/Right Joystick` at all.

So **the `ANALOG_LEFT_*` targets in PLAN.md 3b are load-bearing**, not belt-and-braces: without
them the six `mergeDPADAndLeftStickEvents = false` systems (N64, PSX_DUALSHOCK, PSP, DESMUME,
DOS_AUTO, NINTENDO_3DS) have no analog input at all.

**The cheap fix is a flag, not new synthesis.** `GameViewModelInput.sendStickMotions` already
branches on `ControllerConfig.mergeDPADAndLeftStickEvents`, and the merged path
(`sendMergedMotionEvents`) sends one input to *both* `MOTION_SOURCE_DPAD` and
`MOTION_SOURCE_ANALOG_LEFT`. Forcing merge = true per game on N64 therefore gives a stick-less
pad both a D-pad and a full-deflection analog stick from the same HAT, using code that already
exists and is already exercised by 21 other systems.

Trade-off to verify at Gate 7: merged means D-pad and stick always move together, and the stick
is digital — full deflection or nothing. Fine for kart-racer steering, wrong for anything
needing fine analog control. That is exactly why it belongs per-game in `remap.json`
(`dpadDrivesLeftStick`) rather than as a global setting.

Also worth noting for Gate 7: the pad is physically SNES-style, and the probe shows the button
*labelled* A emits `KEYCODE_BUTTON_A`, B emits `BUTTON_B`, and so on — labels and key codes
agree, so no relabeling layer is needed. Whether each maps to the *retro* button a given system
expects is a per-game question, which is the point of the remap UI.

### Home opens the menu — confirmed on device, plus one fix

`GameViewModelInput` already routes `KEYCODE_BUTTON_MODE` to `sideEffects.showMenu`, so the
Taco's Home button opened the RetroFork menu with no new code. Confirmed on device.

**A second press closed the whole app instead of the menu.** `GameMenuActivity` had no key
handling at all, so the event fell through to the framework. It now consumes `BUTTON_MODE` and
dismisses via the same `onResult { }` path as the Close icon.

Handled on `ACTION_DOWN`, with both DOWN and UP swallowed: the `ACTION_UP` belonging to the press
that *opened* the menu can be delivered to the menu activity, so closing on UP would make the
menu vanish the instant it appeared.

### Probe UI fixes from these runs

- Title rendered under the status-bar clock: Android 15+ draws activities edge-to-edge and this
  one applied no insets. Fixed with `safeDrawingPadding()`.
- Four buttons did not fit one line, wrapping "Close" mid-word, across three different button
  styles. Now a `FlowRow` with one filled primary and three matching outlined secondaries.
- The instructions now tell the user to reset their controller's companion app first, since the
  capture cannot detect vendor-level remapping.


## Vendor-app toggles — a standing rule

The GameSir app's **Button Settings** can remap the pad at the hardware level, before Android
sees anything. Observed set during the first probe run: `Swap D-Pad with Left Joystick` and
`Swap L1 and L2`, both on; `D-Pad Diagonal Lock`, `Swap D-Pad with Right Joystick` and
`Swap R1 and R2` off.

**Rule: keep the GameSir app at defaults and let RetroFork own all remapping.** Building configs
on top of vendor toggles couples them to state that is not in the repo, not in the `Emulation/`
tree, and not synced — reset the pad, pair a second one, or update the GameSir app and every
per-game config silently means something else. It also defeats mission goal 3, which is that
remaps live in the visible tree.

Any future probe capture must record which toggles were set, since nothing in the JSON reveals
them.

## Where the human picks up

**[HUMAN GATE 8] — viewport on device.** Needs the build from commit `8dea1828` or later (the
first one containing all of Phase 4). **Clip the Taco on** and check:

1. **Gameplay sits fully above the pad in portrait.** With the Taco attached and a game with no
   viewport of its own, it should start at Top ⅔ automatically — that is `ClipOnPads` doing its
   job. Nothing to configure.
2. **Adjust it.** In-game **Home → Screen position**: try the three presets, then the height and
   nudge sliders. The line above the sliders shows the exact anchor, height and offset, so a
   value that looks wrong can be read rather than guessed at.
3. **A second game, different viewport.** Confirm they do not leak into each other, as with the
   button remaps.
4. **Rotate out and back.** Landscape has its own placement; a portrait setting must not follow
   the phone sideways, and coming back must restore what portrait had.
5. **The library UI.** With the pad attached, the bottom of the app — including the navigation
   bar — should sit above it. **The 96dp inset is a guess and almost certainly wrong**; say
   whether it is too much or too little and it becomes a real number.
6. **Touch overlay.** With the pad connected it should stay hidden (this is upstream behaviour,
   verified by reading, not by running).

Report fit plus any aspect-ratio or dead-zone weirdness.

**[HUMAN GATE 7] — remaps on device.** Install **build 53 or later**. Everything below is new and
has never run on hardware; only the unit-tested logic underneath it has.

1. **Two different layouts.** Start a game, press **Home** to open the menu →
   **Controls for this game**. Tap a function, then press the button you want it on. Do this for
   two games — e.g. SNES standard, and N64 with something deliberately different.
2. **Check each holds.** Return to each game and confirm its own layout is in force, and that the
   other game's is unaffected.
3. **Menu still works.** Home should still open and close the menu.
4. **Hand-edit the file.** Open
   `Emulation/configs/<system>/<rom file name>.remap.json` in a text editor, swap two bindings
   (e.g. `"KEYCODE_BUTTON_A": "RETRO_B"` and `"KEYCODE_BUTTON_B": "RETRO_A"`), relaunch the game
   and confirm it applied. **This is the point of the whole design** — the file is the source of
   truth, not a cache of app state.
5. **N64 analog**, if you want it: add `"dpadDrivesLeftStick": true` to the racer's config, or
   bind the D-pad to `ANALOG_LEFT_*`. Expect digital, full-deflection steering — that is the
   documented trade-off, not a bug.
6. **The D-pad synthesis check** (needs build **56 or later**, ~30 seconds). Settings → Input →
   **Controller probe**, turn on the switch labelled *"Let the system also handle stick and D-pad
   motion"*, press **Clear**, then press each D-pad direction once.
   - **`AXIS_HAT_X/Y` rows only** → Android is not converting the hat into D-pad keys, so
     controller navigation of the app (backlog B2a) has to synthesise them itself. Larger job.
   - **`KEYCODE_DPAD_*` rows appear too** → the framework does the conversion, and B2a is mostly
     adding focus targets and focus visuals. Smaller job.

   Why the switch is needed: the probe normally *consumes* motion events, and Android only
   synthesises D-pad keys from events an app leaves unhandled — so without it the answer is
   always "no" regardless of the truth. Turn it back off afterwards; it is only for this check.
7. **Report per item**, plus the Diagnostics log if anything misfires. Unknown keys and targets
   are logged as `Remap config: …`, which is where a typo shows up.

Things most likely to be wrong, since they have never run on hardware: press-to-assign capture
timing, whether the analog motion path reaches the emulator at all, and whether
`dpadDrivesLeftStick` actually overrides the system controller config in a live session.

The next gate is **[HUMAN GATE 7] — remaps on device**, once the resolver and the
remap UI exist.

## Gate 5 outcome (2026-08-01, build 0.23) — PASS

- OneDrive sign-in completes against real Microsoft servers. **PASS**
- `Emulation/` appears in OneDrive with the mirrored tree. **PASS**
- A new local save uploads. **PASS**
- Deleting a local `.srm` and syncing restores it. **PASS**
- **Convergence confirmed.** Two syncs three minutes apart:
  `13:36:54 snes/Platformer.srm -> UPLOAD_NEW` then
  `13:39:51 snes/Platformer.srm -> NOTHING`. The `fileSystemInfo` PATCH sticks on real
  Graph, so the differ sees both sides as identical and stops. This was the single riskiest
  assumption in Phase 2 and it holds.

The log also vindicated the stale-redirect diagnosis rather than leaving it a guess: four
`Discarding OneDrive redirect with unexpected state` lines at 12:17, one per Continue tap.

### States sync — verified separately (2026-08-01, build 0.23)

The 13:36/13:39 log had no `Syncing states` line because the "Sync states" multi-select was
empty, so `cores` was empty and `performSync` skipped the branch — expected, not a bug.

Re-run with **SNES9X** and **Mupen64Plus-Next** selected:

```
14:26:21.748  Syncing states: 4 remote, 4 local, 4 to consider
              n64/Racer.n64.state               -> NOTHING
              n64/Racer.n64.state.metadata      -> NOTHING
              snes/Platformer.smc.state         -> NOTHING
              snes/Platformer.smc.state.metadata -> NOTHING
```

`4 remote` means the uploads landed on an earlier run; the 14:13 run already showed them
converged. **This confirms the core→systemId widening** (`systemIdsForCore`): two cores selected,
files under *both* `n64/` and `snes/` passed `SyncPlanner.filterKeys`. A broken widening would
show `0 to consider` against 4 local files.

Saves converged in the same run (`2 remote, 2 local, 2 to consider`, both `NOTHING`).

**Chunked upload — exercised 2026-08-02, build 50.** A throwaway `snes/Chunk test` file was
dropped into the saves tree:

```
09:42:53.725  snes/Chunk test -> UPLOAD_NEW
09:43:42.225  (next log line — 48.5 s later)
09:44:15.508  snes/Chunk test -> NOTHING
```

48.5 seconds against ~2 s for the kilobyte saves, then convergence on the second sync — so the
`fileSystemInfo` PATCH lands correctly after a resumable upload too, which was the real risk.

**Confirmed by the file size: `Chunk test` is 32.43 MB** (Files app screenshot), which is 8x the
4 MB `SIMPLE_UPLOAD_LIMIT`. So the resumable branch definitely ran: roughly ten 3.2 MiB chunks,
and 48.5 s for 32 MB is about 670 KB/s — a sane mobile rate.

That closes the last unverified path in Phase 2. Proven end to end:
`createUploadSession`, the 320 KiB-multiple chunk loop across ~10 chunks, and — via convergence
to `NOTHING` — the `fileSystemInfo` PATCH applying correctly *after* a resumable upload, which is
the part the chunked path does separately and could have silently skipped.

The log itself could not show this at the time: `upload()` picked its branch silently, so the
size had to come from a screenshot. Now fixed — it logs
`"Uploading <path> (<n> bytes) via resumable upload session | simple PUT"`, so any future check is
one line rather than an inference from timings.

### What it took to get sign-in working

Three real bugs, none of which unit tests could have caught:

1. **`redirect_uri` mismatch** → `invalid_request`. Azure stores the Android redirect with the
   signature hash **percent-encoded** (`…/abc123%3D`) and compares against that literal; we sent
   the decoded form. Encoding it makes `%` reach the wire as `%25`, which Azure decodes back to
   `%3D` — which is exactly what MSAL does. The manifest intent filter keeps the **decoded** hash,
   because Android matches `android:path` against `Uri.getPath()`. Both forms are correct in their
   own place; that asymmetry is the whole trap.
2. **Activity lifecycle.** `onCreate` ignored `intent.data`, so a redirect landing on a fresh
   instance started a *second* authorization and invalidated the code it was handed. `onResume`
   finished the activity immediately after launching the browser, because it runs right after
   `onCreate`. A stale redirect (each attempt regenerates the PKCE state) reported FAILED over
   the attempt the user was watching — now reported as STALE and silent.
3. **Settings screen never refreshed.** `flow { emit(buildState()) }` emits once, which was fine
   upstream where sign-in recreated the screen. Sign-in succeeded while the screen went on saying
   "tap to connect" with everything greyed out. Now rebuilt on `ON_RESUME`.

## Gate 3 outcome (2026-08-01, build 0.14-debug) — PASS

Reported by the human, log reviewed:

- All Files access granted; `Emulation/` tree appears in the Files app. **PASS**
- Saves written to `Emulation/saves/snes/`, states to `Emulation/states/snes/`. **PASS**
- Loading existing saves works. **PASS**
- Diagnostics screen produced a shareable log; both main and game processes log correctly,
  no warnings or errors anywhere in it. **PASS**

**"Deleting the .srm does not make the game start fresh" is not a bug and not a regression.**
Lemuroid writes an *autosave state* on every exit (`GameViewModelSaves.write ... writingAutoSave=true`)
and restores it on launch whenever the autosave pref is on, which is the default —
`GameLoader.kt` loads `statesManager.getAutoSave(...)`. An autosave state is a whole-machine
snapshot, so it carries the cartridge SRAM inside it and wins over the deleted `.srm`.
Upstream behaves identically; build 0.9 did too.

The Gate 3 instruction in `PLAN.md` (and the copy of it in this file) was simply wrong on this
point. **The correct check is: delete the `.srm` *and* the `.state`, or turn autosave off
first.** Do not "fix" this in code — it is intended behaviour.

**Migration verified (build 0.16).** It logged `0 saves, 0 states, 0 unsorted`, and a silent
no-op looks identical to a broken migration — so the app was taught to report on itself. Both
legacy directories came back **empty**, confirming there was genuinely nothing to move. Gate 3
is fully closed.

That check produced a permanent feature rather than a throwaway probe: the pre-RetroFork
directories live under `Android/data/<package>/`, which modern Android will not let the Files
app browse, so answering "where did my save actually go?" otherwise requires a cable — the one
thing this project exists to avoid. **Settings → Diagnostics → Storage** now reports the
resolved root, whether it is visible in Files, whether the migration marker exists, and a
listing of both the current tree and the legacy locations. It is also written to the log at
every startup, so any shared log carries it.

Note the migration ran twice (20:58 and 21:03), which means the `.retrofork-migrated` marker in
the tree root disappeared between runs — most likely the human deleting things inside
`Emulation/` during testing. Re-running is idempotent and harmless.

## Gate 1 outcome (done, verified 2026-08-01)

Secrets are set and **verified from the shipped APK**, not just assumed: build 7 reports
`Release-keystore signed: true`, and `apksigner` recomputed the certificate hash from the
release APK itself.

- **Package name:** `com.jarret.retrofork`
- **MSAL signature hash:** not recorded here. See below.

**Correction to the Gate 1 note, which matters at [GATE 4]:** only **one** hash needs
registering in Azure, not two. The debug build type uses `signingConfig = signingConfigs["release"]`,
so once the secrets existed both APKs became signed by `retrofork.jks` and share that single
hash. The debug-keystore hash printed by `bootstrap-keystore.yml` is now irrelevant — ignore it.

**The hash is no longer published, ahead of this repo going public.** It was in this file, in the
`latest` release notes and in every job summary — three copies of a value that only ever needed to
exist once, at Gate 4, which has long since passed.

It is not a secret: it derives from a public certificate and `apksigner verify --print-certs` will
recompute it from any shipped APK in seconds. The reason to stop broadcasting it is narrower —
published together with the package name it spells out the redirect URI
`msauth://com.jarret.retrofork/<hash>`, and any Android app can declare that same intent filter.
PKCE is what actually defeats that attack, and it is implemented; this just removes the invitation.

**One copy remains, and has to.** `lemuroid-app-ext-free/build.gradle.kts` keeps it as the fallback
for `RETROFORK_ONEDRIVE_SIGNATURE_HASH`, and **CI does not set that variable** — so the fallback is
the live value in every build. Deleting it would ship an app whose OneDrive sign-in cannot work.
Moving it to an Actions secret is the real fix and is not done yet; until then, removing the other
three copies is tidying rather than concealment.

## Phase 2 decision: no MSAL — hand-rolled OAuth2 + PKCE

**`PLAN.md`'s appendix is wrong on this point**, and the plan itself says to re-confirm appendix
facts before relying on them. Verified against Maven Central on 2026-08-01:

MSAL `8.4.1` depends on `com.microsoft.identity:common:24.5.0`, which declares as **non-optional
runtime** dependencies:

| Dependency | Problem |
|---|---|
| `com.google.android.gms:play-services-fido:20.1.0` | Play services |
| `androidx.credentials:credentials-play-services-auth:1.2.2` | Play services |
| `com.microsoft.device.display:display-mask:0.3.0` | **Not on Maven Central** (404) — needs Microsoft's Duo SDK feed |

So "MSAL has no Play-services dependency" is false today. Using it would violate mission
requirement 1 (*free flavor, zero Play services*) — which is the whole reason upstream maintains
a separate free flavor — and would need an extra Maven repository.

**Decision: implement the OAuth2 authorization-code flow with PKCE directly** (Custom Tab +
OkHttp), and drop MSAL. Rationale:

- Zero Play-services surface, no extra Maven repo, a fraction of the dependency weight.
- Fully unit-testable with MockWebServer, which matters more than usual here: the emulator smoke
  test does not work on this repo's runners, so anything not covered by JVM tests is only ever
  verified by a human doing a 5-minute install cycle. Excluding MSAL's Play dependencies and
  hoping nothing loads them at runtime is exactly the kind of failure that would only surface
  on-device.
- The Azure registration already done at Gate 4 works unchanged: the `msauth://` redirect it
  generated is just a custom-scheme URI, and the app owns the intent filter for it.

**No re-registration needed.** Endpoints are the `/consumers` tenant (personal Microsoft
accounts): `https://login.microsoftonline.com/consumers/oauth2/v2.0/{authorize,token}`.
`offline_access` (granted at Gate 4) supplies the refresh token that replaces
`acquireTokenSilent` for background syncs.

## Repo / branch conventions

- Default branch: **`main`**, as `PLAN.md` always intended. It was
  `claude/plan-status-setup-4zwven` from Phase 0 until 2026-08-08 because the cloud-session harness
  pinned pushes there; renamed once that stopped being a constraint, ahead of the repo going public.
  The promotion was the no-op this file predicted — `main` was already in every trigger list.
- `upstream` remote = `https://github.com/Swordfish90/Lemuroid`, full history fetched, so
  future rebases work. Branch is based on upstream `master` @ `53752bf2` (release 1.17.0).
- Commit prefix: `[phase-N]`.
- `lemuroid-cores` stays a submodule pointing at upstream `LemuroidCores` (`fee2e824`) —
  prebuilt cores, never modified, never vendored here.

## Session environment constraints (learned the hard way — don't re-discover)

- **No in-session Android builds.** `dl.google.com` is blocked by this session's egress
  policy (403 on CONNECT), so the Android SDK cannot be installed in the sandbox. Maven
  Central, `maven.google.com` and `services.gradle.org` *are* reachable, but without the SDK
  platform there is no local compile. This is the fallback `PLAN.md` anticipates: **push and
  read the Actions logs**. Do not burn time retrying the SDK install.
- **Tag pushes are rejected (HTTP 403).** The git proxy only allows the designated branch, so
  `git tag phase-N && git push` does not work — a session cannot tag `phase-N` at all. Use
  **workflow_dispatch** to run a workflow by hand. (`smoke.yml`'s tag trigger is commented out
  anyway; see the BLOCKED section.)
- **`api.github.com` returns 403 to plain `curl`** from this sandbox — the repo is private and
  the session has no token to hand it. CI status and logs must go through the GitHub MCP tools
  (`actions_list`, `get_job_logs`), not a shell poll. A `curl`-based watcher will simply never
  fire, which reads exactly like "CI is still running".
- `get_job_logs` with `failed_only` returns the *tail* of the job, which for a Gradle failure is
  the cleanup epilogue, not the error. Ask for the specific `job_id` with a larger `tail_lines`
  to reach the `e: file://…` lines.
- CI timings, so nobody thinks a run has hung: `assembleFreeDynamic` (debug + R8 release)
  takes **~14 min**; ktlint ~1 min; the checkout with submodules ~40 s.
- **The emulator smoke test does not work here** — see the section below.
- **Check ktlint locally instead of burning CI cycles on it.** No Android SDK is needed — the
  ktlint CLI is a plain JVM jar and Maven Central is reachable:

  ```
  curl -sL -o ktlint.jar \
    https://repo1.maven.org/maven2/com/pinterest/ktlint/ktlint-cli/1.0.1/ktlint-cli-1.0.1-all.jar
  java -jar ktlint.jar $(git diff --name-only upstream/master...HEAD -- '*.kt')     # check
  java -jar ktlint.jar -F $(git diff --name-only upstream/master...HEAD -- '*.kt')  # auto-fix
  ```

  **Verify with `java -jar ktlint.jar --version` before trusting a clean run.** A jar cached in
  the scratchpad from an earlier session may be a different version, and a `[ -f ]` guard around
  the download will silently keep it — that produced a round of phantom violations.

  **Use 1.0.1 specifically** — it is what ktlint-gradle 12.1.0 pins. Newer ktlint (1.7.x) enables
  rules like `chain-method-continuation` that this project's CI does not, and "fixing" those
  produces a diff CI never asked for. Three separate CI runs were spent on one-violation-at-a-time
  ktlint failures before this; each costs ~13 minutes.

## Done

- [x] **Gate 0** — private repo, session connected, phone ready (reported by human).
- [x] **Gate 1** — keystore bootstrapped, four secrets set, release signing verified from the
      shipped APK (build 7). See "Gate 1 outcome" above for the MSAL hash.
- [x] **Gate 2 — PASS** (build 0.9-debug, 2026-08-01). Human installed from `latest`, pointed
      RetroFork at a ROM folder and played a game: audio, video and touch controls all good.
      The whole phone-first pipeline — CI builds, tap-to-install, run on device — is proven.
- [x] Upstream Lemuroid imported with full history; `upstream` remote added.
- [x] `PLAN.md` at repo root; this file.
- [x] Rebrand: `applicationId` `com.jarret.retrofork`, app label "RetroFork".
- [x] Version stamping: `versionName 0.<run_number>` from CI, shown on the Home screen.
- [x] `build.yml` and `bootstrap-keystore.yml`. (`smoke.yml` exists but does not work here —
      see the BLOCKED section below. It is the only Phase 0 item not delivered.)
- [x] **Pipeline proven end to end**: run #2 green, `latest` pre-release carries
      `RetroFork-debug.apk` (32 MB) and `RetroFork-release.apk` (11 MB), versionName `0.2`.
- [x] ktlint + unit-test job green (upstream ships no tests yet; Phase 1 adds the first ones).

## Phase 1 — what shipped

- **`DirectoriesManager`** resolves an `Emulation/` root on shared storage (default
  `/storage/emulated/0/Emulation`, overridable via the `retrofork_emulation_root` pref) with
  `saves/`, `states/`, `configs/` and `logs/` underneath, **keyed by `Game.systemId`**. With no
  All Files access it builds the same tree inside app-private storage, so the app never breaks
  — it just goes invisible.
- **Layout changes from upstream**, both of which the migration handles:
  saves went from flat `saves/Game.srm` to `saves/<systemId>/Game.srm`; states went from
  `states/<coreName>/` to `states/<systemId>/`. Core name was the wrong key — mgba serves both
  GB and GBA.
- **`EmulationTreeMigration`** — one-shot, marked by `.retrofork-migrated` in the tree root.
  Deliberately a no-op until All Files access exists, otherwise it would migrate into
  app-private storage and then mark itself done, so the real migration would never run. Copies
  and size-verifies before deleting, so an interrupted run loses nothing. Unmatched files go to
  `_unsorted/`.
- **`RetroForkLogger`** is a `Timber.Tree`, so every pre-existing `Timber` call in every module
  lands in `Emulation/logs/retrofork.log` with no call-site changes. 1 MB cap, one previous
  generation kept, single background writer thread so it never blocks the emulator.
- **`RetroForkCrashHandler`** writes `crash-<timestamp>.txt` with build number and device, then
  defers to the previous handler. Installed via `DiagnosticsInitializer` in **both** the main
  and game processes — an emulator-process crash is the one hardest to diagnose without adb.
- **Settings → Diagnostics** shows the log tail with Copy and Share. Share sends the file itself
  through a `FileProvider` (authority `${applicationId}.fileprovider`, paths in
  `res/xml/file_paths.xml`) and flushes the writer queue first, so the newest lines are included.
- **First tests in the repo.** Path shapes and state-file naming were extracted into pure
  helpers (`EmulationTreePaths`, `StateFileNaming`) precisely so they are testable without an
  Android context. `junit` added to `retrograde-app-shared`. CI now runs unit tests *before*
  ktlint, so a formatting nit cannot mask a real test failure.
- `GameDao.selectAll()` added for the migration's game lookup.

## Next

- [x] **[HUMAN GATE 3] — PASS**, migration verified empty-to-empty (see "Gate 3 outcome").
- [x] **[HUMAN GATE 4] — PASS**, Azure app registered (see "Phase 2 decision").
- [x] **[HUMAN GATE 5] — PASS**, sync verified on device (see "Gate 5 outcome").
- [x] **[HUMAN GATE 6] — PASS**, native-defaults capture in `docs/taco-buttons.json`.
- [ ] Phase 3b/3c — config schema, per-game override resolver, remap UI. All of it waits on
      the capture from Gate 6.

## Phase 3 — what shipped so far

- **`ProbeCapture` / `ProbeRecorder`** (`retrograde-app-shared/.../lib/input/`) — the capture
  model and its accumulation rules, deliberately free of `android.view.KeyEvent` so the whole
  thing unit-tests on the JVM. Key repeats are dropped; axis excursions record once per
  direction on the crossing into a 0.5 threshold, with the opposite direction cleared explicitly
  so a D-pad snapping left-to-right (which never passes through the dead zone) still registers.
- **`ControllerProbeActivity`** — intercepts at `dispatchKeyEvent` / `dispatchGenericMotionEvent`
  and consumes everything, which is the only way to observe Back and Menu. Writes
  `Emulation/configs/taco-buttons.json`; Share sends it out via FileProvider.
- Reached from **Settings → Input → Controller probe**. A separate activity, not a nav route:
  swallowing every key would trap the shared navigation host.
- Not yet flag-gated — PLAN.md 3c asks for that; it stays visible until Phase 3 closes.

### 3b — config schema and resolver (shipped)

`retrograde-app-shared/.../lib/input/remap/`:

- **`RemapTarget`** — one flat enum of everything a button can be bound to: `RETRO_*` pad
  buttons, `ANALOG_LEFT/RIGHT_*` synthetic deflection, `ACTION_*` app functions, and `UNBOUND`.
  `UNBOUND` is not the same as absent: absent inherits the device default, `UNBOUND` means the
  button deliberately does nothing. **The names are the serialized form and therefore API** —
  renaming one breaks every config already written into the tree.
- **`GameRemapConfig`** — `Emulation/configs/<systemId>/<rom file name>.remap.json`. Keeps the
  ROM extension in the file name, so `Platformer.smc` and `.sfc` do not collide.
  Reading is lenient (`ignoreUnknownKeys`, `isLenient`) and `fromJsonOrNull` returns null rather
  than throwing, because a config with a stray comma must not stop a game from launching.
  Configs are partial by design.
- **`RemapResolver`** — pure, no Android types, key-code names resolved through an injected
  lookup so merge precedence is unit-testable. Overrides win, defaults fill the rest. Unknown
  keys and unknown targets are skipped *and reported* via `problems`, which the caller logs —
  otherwise a typo in a hand-edited config is invisible. A config from a newer version loads with
  a note instead of being rejected, so a file synced from a later build is not stranded.

- **`RemapStore`** — the `Emulation/configs/` I/O. Writes atomically (temp then rename) because
  these files are a sync target: a truncated config is one the resolver silently ignores, which
  from the user's side is indistinguishable from a remap that never saved. Takes a `File` root
  rather than a `DirectoriesManager` so it tests against a `TemporaryFolder`. Deleting a config
  *is* reset-to-defaults, and `copy` backs "copy from another game" (across systems too).

Verified green in CI run 40 (`40af530e`): 35 tests across the three classes, ktlint clean.
### 3c — wiring and the remap UI (shipped)

- **`RemapBridge`** (`lemuroid-app/.../shared/input/remap/`) — declarative tables only:
  `RemapTarget` ↔ Android key code, plus name lookup. Lives here rather than in the shared module
  purely because `KeyEvent` constants cannot go there. `keyCodeFromName` maps `KEYCODE_UNKNOWN`
  to null, so a typo in a hand-edited config is reported rather than silently binding key code 0.
- **`RemapSession`** — one game's remap, read on first use rather than loaded in the background.
  A background load races the input flows, which start immediately, and the first press of a game
  could miss its remap. Seeds the resolver's defaults from the device's existing upstream
  bindings, which is what makes a partial config override rather than replace.
- **`GameViewModelInput`** — three hook points. The key flow consults the per-game target before
  the device binding. Analog targets accumulate in `AnalogStickState` and are pushed as motion,
  never as key events. Actions fire on press only. `UNBOUND` is swallowed rather than falling
  through as its unmapped self. `dpadDrivesLeftStick` overrides
  `ControllerConfig.mergeDPADAndLeftStickEvents` in `sendStickMotions`.
- **`GameMenuControlsScreen`** — press-to-assign, reached from the in-game menu. Assigning a
  button removes it from whatever it drove before, so one button never fires two targets. Reset
  deletes the config, because absence *is* defaults. Copy-from lists every config in the tree
  (`RemapStore.listConfigured`), excluding this game.
- **Key capture beats close-on-Home** in `GameMenuActivity`, otherwise Home could not be assigned
  to anything — the button most worth assigning on this pad. The matching release is swallowed so
  it cannot register as a second assignment.

Known rough edges, deliberate for now: the config is read and written on the main thread (a few
hundred bytes, once per screen), and the target list shows raw enum names rather than friendly
labels.

### Two bugs CI caught before the gate ran

1. **`InputDevice.getDeviceIds()` is an `IntArray`**, which has `map` but no `mapNotNull`. Broke
   `:lemuroid-app` compilation outright. The idiom already in `InputDeviceManager` —
   `.map { }.filterNotNull()` — is the fix.
2. **Axis rearm never happened.** `recordAxis` kept held state under
   `"<descriptor>/<axis>/<direction>"` while the dead-zone branch removed
   `"<descriptor>/<axis>"`, a key that never existed. Once a direction had been pressed,
   releasing and pressing it again was silently dropped — a probe run could not repeat a D-pad
   direction, and it would have looked like a dead button. Now each axis tracks its *current*
   direction, which also covers a snap to the opposite extreme that never passes through the
   dead zone.

The second one is the argument for unit tests running before ktlint in `build.yml`: a style
failure would have masked it, and no amount of on-device probing would have explained it.

**Verifying pure logic without Gradle:** the Android SDK is unavailable here, so `ProbeRecorder`'s
state machine was ported to a throwaway Python script and run against all eleven test cases. The
old logic failed exactly one — `dead zone rearms the axis` — and the new logic passed all of them,
which CI then confirmed. Worth repeating for any pure-Kotlin logic rather than spending a
~15 minute CI round on a guess.

## Phase 2 — what shipped

- **`OneDriveAuth`** — OAuth2 authorization code + PKCE against the `consumers` tenant. No client
  secret (correct for a public client; an embedded one would be readable anyway). Handles
  Microsoft's **refresh-token rotation** — every token response may carry a replacement and the
  old one stops working, so failing to persist it means silent sign-out days later. A `400` from
  the token endpoint clears stored credentials, so a grant revoked from the Microsoft account
  page shows as "not signed in" instead of retrying forever.
- **`ActivateOneDriveActivity`** — Custom Tab for sign-in; the same activity receives the
  `msauth://` redirect via an intent filter, which is why no MSAL library is needed. `singleTask`
  so the redirect returns to the running instance. Tapping it while signed in signs out.
- **`GraphClient`** — listing with **paging** (`@odata.nextLink`) and recursion into system
  subfolders; download; simple `PUT` below 4 MB; `createUploadSession` + 320 KiB-multiple chunks
  above it (PSP and N64 states exceed the ceiling routinely). A `401` refreshes the token and
  retries once, because a long sync can outlive the token it started with.
- **The timestamp stamp is the load-bearing detail.** Every upload follows with a PATCH setting
  `fileSystemInfo.lastModifiedDateTime` to the local mtime. Without it the remote copy is always
  newer than local, so the next sync "sees" a remote change, downloads it back, and the two sides
  ping-pong forever. There is a test asserting exactly this PATCH. Comparison is at **second**
  precision because Graph stores no sub-second component.
- **Remote layout mirrors local**: `/Emulation/{saves,states,configs}` on the drive root, so the
  OneDrive copy is browsable and recognisable rather than hidden in an app-data folder (which is
  where the play flavour's Drive implementation puts it).
- **States are selected per system id**, widened from the chosen cores via
  `GameSystem.findSystemForCore`, matching the Phase 1 layout change.
- **Bug fixed in passing:** `computeStatesSpace` still summed the old `states/<coreName>/`
  directories after Phase 1 moved them to `states/<systemId>/`, so the settings screen reported
  0 B for every core.
- **Tests:** MockWebServer covers paging, both upload paths, the timestamp PATCH, the 401 retry,
  download and path escaping; the differ is a pure `SyncPlanner` with its own tests. `GraphClient`
  takes a `TokenProvider` interface rather than the concrete auth class purely so it is reachable
  from JVM tests.

## Phase 0 decisions worth remembering

- **Variant: `freeDynamic`, not `freeBundle`.** Both exist (`opensource` × `cores`
  dimensions). `bundle` embeds ~628 MB of cores for 4 ABIs; `dynamic` downloads the one core
  a game needs from `github.com/Swordfish90/LemuroidCores` at tag `1.17.0` (see the free
  flavor's `CoreUpdaterImpl` — plain GitHub, **no Play services**, so the free-flavor
  constraint holds). That keeps each install cycle at ~32 MB instead of hundreds, which
  matters when every test costs a phone download. Cores land in internal storage and survive
  same-signature upgrades, so they download once.
- **ABI filter `arm64-v8a` + `x86_64`.** The phone needs arm64; x86_64 keeps the APK
  installable on the CI emulator that `smoke.yml` uses.
- **Debug and release share one `applicationId` and one signing config.** Upstream's
  `.debug` suffix was removed. Consequence: the two APKs install over each other without
  wiping data, and **one MSAL registration with a single hash covers both** (Phase 2) — see
  "Gate 1 outcome" for that hash. (`bootstrap-keystore.yml` also prints a debug-keystore hash;
  it is vestigial now that debug builds use the release signing config. Ignore it.)
- **Release signing degrades gracefully.** `RETROFORK_KEYSTORE_FILE` empty/absent → fall back
  to `debug.keystore`, so the pipeline produces installable APKs before Gate 1. (Run #1 died
  here: an empty env var reached `file("")`, which Gradle rejects. Blank is now treated as
  absent.)
- **`latest` is deleted and recreated each build** rather than having assets appended, so the
  asset URLs stay stable and always match the newest run.
- Kotlin namespaces stay `com.swordfish.lemuroid` — only `applicationId` changed. Renaming
  ~1000 files' packages would buy nothing and would wreck upstream rebases.

## Verified repo facts (session 1, 2026-07-31)

Checked against the source, not assumed:

- Flavor dimensions `opensource` (`free`/`play`) × `cores` (`bundle`/`dynamic`); build types
  `debug`/`release`. Tasks: `assembleFreeDynamicDebug`, `assembleFreeDynamicRelease`,
  `assembleFreeDynamic` (both).
- APK output paths: `lemuroid-app/build/outputs/apk/freeDynamic/{debug,release}/*.apk`.
- Upstream `versionCode` 252 / `versionName` 1.17.0; RetroFork uses `1000 + run_number`.
- The app label comes from `resValue("string", "lemuroid_name", …)` **per build type** in
  `lemuroid-app/build.gradle.kts` — not from `strings.xml`. Consumed by `AndroidManifest.xml`
  (`android:label`) and `app/tv/channel/ChannelHandler.kt`.
- Main activity for smoke/launch: `com.swordfish.lemuroid.app.mobile.feature.main.MainActivity`.
- `MANAGE_EXTERNAL_STORAGE` is **not** yet in the manifest (Phase 1 adds it); the manifest has
  `READ_EXTERNAL_STORAGE` + `requestLegacyExternalStorage="true"`.
- Free flavor `SaveSyncManagerImpl` is the no-op stub; the play flavor's is the port template.
- No test source sets exist anywhere upstream (`src/test` absent in every module), and no
  junit dependency is declared. Phase 1 must add both.
- ktlint config lives in `.editorconfig` (indent 4, continuation 8, max line 120,
  `ktlint_function_naming_ignore_when_annotated_with=Composable`).

## Phase 1 map (the pre-change survey)

**Done — this section describes the pre-Phase-1 state, kept for reference.**

`retrograde-app-shared/.../lib/storage/DirectoriesManager.kt` is the single source of paths:
`getStatesDirectory()`, `getStatesPreviewDirectory()`, `getSavesDirectory()`,
`getInternalRomsDirectory()` all resolve under `appContext.getExternalFilesDir(null)`;
`getCoresDirectory()` and `getSystemDirectory()` under `filesDir` (leave those alone).

Current on-disk layout differs from `PLAN.md`'s target in a way that matters:

- **Saves are flat**: `saves/<GameFileName>.srm` (`SavesManager.getSaveRAMFileName`), with a
  RetroArch-compatibility comment — no per-system subdirectory today.
- **States are per-core, not per-system**: `states/<coreName>/…` (`StatesManager` passes
  `coreID.coreName`). `PLAN.md` asks for `states/<system>/`, so the migration has to map
  core → system, not just move files.

Consumers to audit when the paths move: `GameLoader` (hands `savesDirectory` **and**
`systemDirectory` to LibretroDroid via `GameData`), `SavesManager`, `StatesManager`,
`StatesPreviewManager`, `BiosManager`, `CoreID` asset managers, both `SaveSyncManagerImpl`s,
`SettingsInteractor`, `StorageFrameworkPickerLauncher`, `MainActivity`, `TVSettingsActivity`,
and the DI wiring in `LemuroidApplicationModule` (lines ~223–330).

## BLOCKED: emulator smoke test (`smoke.yml`)

The one Phase 0 item that is **not** delivered. Three attempts, three identical failures —
`Timeout waiting for emulator to boot`. The APK is built fine each time but is never
installed, so the workflow proves nothing:

| # | Config | Result |
|---|---|---|
| 1 | API 34 `google_apis`, `pixel_6` profile, 4 GB RAM | timed out at 10 min |
| 2 | API 34 `google_apis`, no profile, 2 cores, 30 min ceiling | timed out at 31 min |
| 3 | API 30 `aosp_atd` (the CI-targeted image), 20 min ceiling | timed out at 20 min |

Per `PLAN.md`'s autonomy contract (two failed fix attempts → stop and report), I stopped here.
The `phase-*` tag trigger is **commented out** so gate tags do not paint a misleading red X;
`workflow_dispatch` still works.

**The KVM hypothesis was WRONG — measured 2026-08-02.** A dedicated `runner-info` job in
`build.yml` reports:

```
cpus:   2
memory: 7.8Gi
kvm:            PRESENT
usable-before:  no      crw-rw---- 1 root kvm
usable-after:   yes     crw-rw-rw- 1 root kvm
```

`/dev/kvm` exists. It is merely not accessible by default, and the standard udev rule fixes it —
**and `smoke.yml` has already applied that rule since attempt 3** (`4f5c96aa`, verified in git
history). So attempt 3 ran with working hardware acceleration, on the lightest CI-targeted image,
and still timed out at 20 minutes.

**The cause is therefore unknown.** Not "no virtualisation". Anyone picking this up should not
repeat that reasoning — it is measured false. Diagnosing it properly means capturing the
emulator's own boot log, which costs a ~20 minute run per iteration, and nothing depends on it.

Why the earlier check was never read: the diagnostic lived early in a long job, and a Claude Code
session can only fetch the *tail* of an Actions log. Verbose post-job Gradle output buried it. The
fix was a job of its own whose whole log is ~30 lines — worth remembering for any future CI
diagnostic.

**Options:**
1. **Accept it — CHOSEN 2026-08-02.** Phases 1+ self-verify through JVM unit tests, which have
   caught the bugs that actually mattered (the axis-rearm defect, the resolver merge rules).
   Crash-on-launch gets caught by the human at each gate — one wasted 5-minute cycle,
   occasionally. Costs nothing, blocks nothing. Revisit only if launch crashes become a pattern.
2. Make the repo **public**, which gets 4-core runners with KVM (this is a GPL fork of a
   public project, so there is nothing secret in the code — but note the secrets stay secret
   either way, and a public repo means public release APKs).
3. Pay for a **larger runner** with nested virtualisation.
4. Replace the emulator check with a **Robolectric** JVM test that instantiates the main
   activity. Catches a subset of launch crashes, needs no emulator, runs in seconds.

Nothing here blocks Gate 1 or Gate 2 — the build pipeline itself is green and proven.

## Gate 7 — items 1, 3 and 4 PASS (2026-08-03, build 59)

**The decisive test: `"KEYCODE_BUTTON_A": "UNBOUND"` hand-edited into the config → A no longer
jumps in the SNES platformer.** That proves the whole chain in one step — file on disk, parse,
resolve, merge over device defaults, input flow, emulator — and it clears two gate items at once:

- **Item 1 — per-game controls change button functionality. PASS.** The earlier "nothing happens"
  was the no-op explained below, not a defect.
- **Item 4 — hand-editing `remap.json` works. PASS.** The file really is the source of truth; no
  app involvement was needed for the edit to take effect.
- **Item 3 — Home opens and closes the in-game menu. PASS** (build 43 fix, confirmed on device).

`UNBOUND` was the right probe precisely because no default binding can equal it, so the result
could not be accidentally identical to normal behaviour — which is exactly what made the A↔B test
uninformative.

### The design mistake this exposed

`RemapSession` originally read its config **once per game launch**, so an edit made in the in-game
controls screen only took effect after quitting back to the library and relaunching. The stated
reason — bindings should not change under the player's hands — was backwards: the *only* way to
edit them is the in-game menu, so a change made there is intentional by definition.

The cost was not the extra step. It was that a working remap looked like a broken one, which is
what made the earlier A/B no-op so hard to interpret: two different reasons for "nothing
happened", stacked.

Fixed: `RemapSession.invalidate()` on `onResume`, so the config is re-read whenever the game
resumes. Held analog directions are released at the same time — a direction held while the
bindings changed would otherwise stay deflected with nothing left to release it.

**Item 2 — per-game isolation. PASS** (2026-08-03). Two games configured differently; changing
one left the other untouched, verified in both directions.

**Item 5a — synthetic analog from buttons. PASS** (2026-08-03). `ANALOG_LEFT_LEFT` and
`ANALOG_LEFT_RIGHT` bound to X and Y on the N64 racer: those buttons steer the kart and nothing
else does. This is the `AnalogStickState` machine plus `sendSyntheticSticks` running end to end,
and it had no prior hardware coverage at all — it matters most because the Taco has no sticks and
its D-pad emits HAT axes, so `ANALOG_*` bound to *buttons* is the only route to analog input that
works in every game.

**Item 5b — `dpadDrivesLeftStick`. PASS** (2026-08-03). Flag added by hand to
`n64/Rail shooter.n64.remap.json`; the D-pad now flies the ship, which it does not do otherwise.
The rail shooter was chosen deliberately: the racer's D-pad already steers, so it could not have
distinguished a working flag from a broken one — the same trap as the A/B swap.

That confirms the design decision behind the flag: no new synthesis code, just a per-game override
of `ControllerConfig.mergeDPADAndLeftStickEvents`, reusing the merged path 21 other systems
already run through.

### [HUMAN GATE 7] — PASS

All of PLAN.md's Gate 7 requirements are met: two games hold different layouts independently, the
in-game menu opens from the pad, and a hand-edited `remap.json` takes effect. Items 5a/5b were
additional coverage of the analog paths and both pass.

**Phase 3 is complete.**

Item 6 (the D-pad synthesis check) is *not* a Phase 3 requirement — it was added to size backlog
B2a, and remains outstanding as a ~30 second task whenever convenient.

## Gate 7, first attempt (2026-08-02, build 57) — the A/B no-op

**"Per-game controls save but do not change anything" was not a remap bug.** The diagnostic line
settled it:

```
Remap resolved for 6d1abd6f…: config covers [6d1abd6f…], 16 default bindings,
applied {KEYCODE_BUTTON_X=RETRO_X, KEYCODE_BUTTON_Y=RETRO_Y,
         KEYCODE_BUTTON_B=RETRO_A, KEYCODE_BUTTON_A=RETRO_B}
```

Resolution was correct and the overrides were applied. The problem is that
`LemuroidInputDeviceGamePad.getDefaultBindings()` **already swaps the face buttons
Nintendo-style**:

```
BUTTON_A → BUTTON_B      BUTTON_X → BUTTON_Y
BUTTON_B → BUTTON_A      BUTTON_Y → BUTTON_X
```

So `A→RETRO_B` and `B→RETRO_A` reproduce the default exactly — genuine no-ops. `X→RETRO_X` and
`Y→RETRO_Y` *did* change things (they undo the default swap), but that platformer maps both X
and Y to "run", so the change is imperceptible in that game.

Four correct bindings, four invisible outcomes.

**The actual defect was the UI.** The controls screen listed only per-game overrides, so every row
read as unassigned and there was no way to tell a real edit from a no-op — or to know that
"assign A to RETRO_A" is a *change* while "assign A to RETRO_B" is the status quo.

Fixed: the screen now shows the **effective** binding (device defaults merged with per-game
overrides), and marks per-game overrides with a leading dot.

**Lesson worth keeping:** every layer was individually correct and unit tested, and the assembly
still produced a useless result. The failure was that the UI did not show the state the user was
editing against. No unit test would have caught it.

## Phase 4 — configurable viewport (in progress)

- **`ViewportCalculator` + `ViewportPreset`** (`retrograde-app-shared`) — pure bounds maths, 16
  tests across presets × orientations × clamping. Width is always the full container because the
  core letterboxes inside whatever rectangle it is given; narrowing it would add side bars without
  making the picture bigger. An unknown anchor centres and a nonsense height clamps, both
  deliberately: a hand-edited file must never make a game unlaunchable.
- **Applied via `GLRetroView.viewport`**, the normalised rect upstream already drives from a `Box`
  in the constraint set. A per-game placement overrides it; with none set the `Box` still decides,
  so a game without a config is untouched. Recomputed on orientation change.
- **"Screen position"** in the in-game menu: three presets plus height and nudge sliders, saved per
  game *and* per orientation. Shows the resulting anchor/height/offset as text — a viewport that is
  subtly wrong looks identical to one that is subtly right, which is the same invisible-state trap
  that made a working button remap look broken in Phase 3.
- **`ClipOnPads`** — a connected clip-on pad supplies a default viewport for games that have none.
  **Deviation from PLAN.md 4.3, deliberate:** matched on vendor+product, not on the descriptor in
  `docs/taco-buttons.json`. A descriptor identifies one physical unit, so a second Taco or the same
  one after a reset would silently miss the default; vendor+product identifies the model, which is
  what the rule means. Portrait only — the pad obscures nothing in landscape.
- **PLAN.md 4.4 (touch overlay suppressed with a pad connected) needs no work.**
  `GameViewModelTouchControls.isTouchControllerVisible()` is already
  `getEnabledInputDevices().map { it.isEmpty() }`, so the overlay hides whenever a pad is enabled.
  Verified by reading; confirm by eye at Gate 8.

- **B2b — the app-wide inset.** `rememberClipOnPadAttached()` watches `InputManager` and the main
  `Scaffold` reserves bottom padding while a clip-on pad is present. Reactive rather than a
  setting: the pad clips on and off, and asking someone to toggle a preference to match hardware
  they are holding would be absurd. Padding the scaffold rather than moving anything means every
  screen inherits it and the bottom navigation bar stays reachable.

  **`CLIP_ON_PAD_INSET` is a single 96dp constant, tuned by guess.** It wants to be adjustable,
  but inventing a slider before there is a second pad to calibrate against would be guessing at a
  range as well as a value. Gate 8 is where the number gets judged; expect to change it.

## Gate 8, first attempt (2026-08-03, build 62)

**Item 1 — clip-on default. PASS.** With the Taco attached, a game with no config of its own comes
up in the reduced viewport automatically.

> **Human's observation, not yet acted on:** *"Could have just stayed in same place as with on
> screen controls (prior functionality bumped it down when Bluetooth controller was connected)."*
>
> **Done 2026-08-03, on request.** The clip-on default is no longer a placement at all.
>
> `ClipOnPads.defaultPlacement` and `BaseGameScreenViewModel.clipOnDefault` are gone;
> `viewportPlacement()` now returns only what the game's own config says. In their place,
> `MobileGameScreen` re-emits the touch pads **measure-only** when a clip-on pad is attached in
> portrait — a `Modifier.layout` that measures the child and then does not place it, so it reports
> its size to the constraint solver while drawing nothing and receiving no touches.
>
> That keeps the portrait constraint `gameView.bottom → leftPad.top` meaningful, so the picture
> lands in the touch-play rectangle **by construction**. No percentage to maintain, and it tracks
> the user's pad scale, margin and per-system layout for free — a constant could not.
>
> Not placing the pads matters for more than tidiness: an invisible-but-touchable control under a
> pad resting on the glass would produce stuck inputs.
>
> `TOP_TWO_THIRDS` survives as a manual preset in the menu; it is just no longer anything's
> default.

**Item 2 — viewport edits needed a relaunch. FIXED, needs re-test.** Same symptom the button remap
had, and very nearly the same cause. `invalidate()` on resume did re-read the config, but
`MobileGameScreen` computes the viewport in a `LaunchedEffect` keyed on the layout position and
the orientation. Returning from the menu changes neither, so the fresh placement was read and then
never applied.

`RemapSession` now exposes a `revision: StateFlow<Int>` bumped by `invalidate()`, and the effect
keys on it. Fixed in `a3c0963`.

**Lesson, third time now:** a correct reload is worthless if nothing observes it. Both Phase 3
defects and this one were invisible or unobserved state, never broken logic.

## Gate 8, second attempt (2026-08-03, build 72)

| # | Item | Result |
|---|------|--------|
| 1 | Clip-on default viewport | **PASS** — now the touch-controls rectangle, by construction |
| 2 | Edits apply without relaunch | **PASS**, with a caveat: they land when the menu *closes*, not while sliding |
| 3 | Two games hold different viewports | **PASS** |
| 4 | Rotate out and back | **PASS** — portrait and landscape each keep their own |
| 5 | App-wide inset (96dp) | **NEEDS WORK** — see below |
| 6 | Touch overlay hidden with pad connected | **PASS** — hides and returns as designed |

**Phase 4 is functionally complete.** Item 5 is a tuning problem, not a broken feature.

### Item 2 — why "on close" rather than "live"

The menu is `GameMenuActivity`, a **separate activity** over the game. Nothing is wrong with the
plumbing; the game screen simply is not composing while the menu is on top, so the earliest it can
react is `onResume`. Bumping the revision faster would change nothing.

Live adjustment is not a speed problem, it is a **visibility** problem: you cannot judge a viewport
you cannot see, and the menu covers it. Making it live means moving the viewport controls out of
the menu activity and into the game screen as an overlay — a real change, worth doing only if the
current behaviour proves annoying in use.

### Item 5 — the app-wide inset, and the open design question

96dp is too little. Reported: only Recents and the system row fit; Discover needs a scroll. The
human's preference is **whole rows or nothing** rather than a row cut in half — a snapping or
row-fitting behaviour in the library, which is a separate concern from the inset itself.

Also raised, and the right instinct: the inset should be **one global value shared by the library,
the settings screens and the game menu**, so the whole app agrees on where the pad starts. Today
`CLIP_ON_PAD_INSET` is a private constant in `MainActivity` and `GameMenuActivity` knows nothing
about it.

**Built 2026-08-03.** One global inset, `pref_key_clip_on_inset`, a slider in Settings → Input,
0–320 dp in 8 dp steps, default 96.

- Read through `ClipOnPadInset` / `rememberClipOnPadInset()`, which returns the stored value while
  a clip-on pad is attached **in portrait** and zero otherwise.
- Applied at `MainActivity`'s scaffold (library and every settings page), at `GameMenuActivity`'s
  root, and to the gameplay viewport.
- Triggered by `ClipOnPads.isClipOn`, **not** "any Bluetooth controller". The problem is plastic
  over glass; a pad on the table occludes nothing and should not shrink the app. The slider at 0 is
  the escape hatch if that judgement is ever wrong.
- The per-game `viewport` block still wins outright when set, including over the inset — it was
  chosen while looking at the screen with the pad on, so applying both would double-count. "Use the
  default position" clears it and returns the game to the global inset.
- A 20% floor on the picture, so no slider position can leave nothing to look at.

**I was wrong to argue for keeping gameplay separate.** The reason given here previously — that
deriving gameplay from the touch-controls rectangle was "more accurate than any single number" —
does not survive contact with `BaseLayout.kt`: the pads are sized by `160.dp * lerp(MIN_SCALE,
MAX_SCALE, settings.scale)`, i.e. by a **comfort slider for thumbs**. Making the on-screen buttons
bigger would have shrunk the picture behind a pad that had not moved a millimetre. The occlusion is
a property of the controller and the phone; nothing about it is per-game or per-system. The
measure-only pad reservation from `aa9a766` is removed.

Setting it in Settings rather than the in-game menu also happens to fix the item 2 complaint for
free: the library is visible while the slider moves, so the number is tuned against the thing it
affects instead of from memory.

**Deferred, by decision:** library row-snapping (later), live in-game preview (not wanted).

### Follow-ups from build 74 (all fixed in build 75)

1. **Setting was on Advanced, wanted on Input.** Moved. It describes the controller, so it belongs
   with the controller settings.
2. **Needed a disconnect/reconnect to take effect.** Root cause: `intPreferenceState` caches the
   value in its own `mutableStateOf` and never listens for outside changes, so the slider and the
   library each held a private copy of the same preference. Unplugging the pad happened to rebuild
   the reader, which is why that looked like the trigger. `rememberClipOnPadInsetSetting()` now
   registers an `OnSharedPreferenceChangeListener`; since these preferences are Harmony-backed and
   multi-process, the game process sees writes too.
3. **Not reachable by D-pad.** `LemuroidSettingsSlider` wraps the control in a list row that takes
   no focus — badly wrong for a setting that exists *because* a pad makes the bottom of the screen
   awkward to touch. Replaced with a hand-rolled row that owns the focus, handles left/right in
   `STEP_DP` increments, and draws a focus highlight. Worth watching: this is the first focusable
   thing in the mobile UI, so it doubles as a probe for B2a.
4. **Default 250 dp**, measured on the Pocket Taco, replacing the 96 dp guess.
5. **Viewport screen defaults to Top ⅔**, not Full. Full stopped being true the moment the inset
   existed — with a pad attached the picture is already reduced, so the screen was describing
   something that was not on screen.
6. **Two controls entries in the game menu, one always inert.** The touch overlay is hidden while a
   pad is connected, and per-game remapping needs a pad to remap, so each row did nothing in the
   other's state and the label gave no clue which. Now exactly one shows, chosen by whether a
   gamepad is connected. Deliberately *not* the requested "make Edit touch controls open the
   controls page", which would have left two rows navigating to the same place.

### [HUMAN GATE 8] — PASS (build 75)

All six follow-ups confirmed on the phone: setting on the Input page, live while dragging, **D-pad
reaches and drives the slider**, 250 dp and Top ⅔ both good as defaults, one controls entry.

The D-pad result is the useful one beyond this feature. Focus, a focus visual and directional key
handling all worked first try on the first focusable control the mobile UI has ever had — so B2a is
repetition of a known-good pattern rather than an unknown.

**Phase 4 is complete.**

### Two more from build 75

- **Slider hysteresis** — landed on different values going up versus coming down. Two causes, both
  real: Material's `steps` counts stops *between* the endpoints, so `MAX_DP / STEP_DP` gave 41
  intervals across 320 dp and put every stop at a fraction of a dp; `toInt()` then truncated, and
  the float error differs by approach direction. Now `SLIDER_STEPS = MAX_DP / STEP_DP - 1` with
  `STEP_DP = 10` (a divisor of both 320 and the 250 default, so the default sits *on* the grid),
  and a `snap()` that is idempotent so a value cannot drift by being set twice.
- **Asymmetric menu labels.** "Edit Controls" versus "Controls for this game" gave no clue which
  did what. Now "On-screen controls" and "Controller buttons", with subtitles carrying the scope —
  the touch layout is per-system, the remap is per-game, and that difference is worth stating since
  mistaking one for the other cost three rounds at Gate 7.

## Phase 5 — hardening and final (in progress)

**5.1 — sync overwrites are named.** Each replacement logs at WARN with the direction, and the
last sync's overwrites are stored and shown under the Manual Sync row, naming up to three files.
Not a snackbar as PLAN.md says: sync usually runs from a WorkManager job with no activity on
screen, so a transient message would often have nobody to show it to.

> **PLAN.md 5.1 asks for something the planner cannot do.** "Both-sides-changed" requires knowing
> what the previous sync left behind; `SyncPlanner.decide` compares two timestamps with no memory,
> so a genuine conflict and a routine catch-up are indistinguishable to it. Reporting *every*
> overwrite is the honest approximation. True conflict detection needs a stored baseline — worth
> doing only if a save is ever actually lost this way.

**5.2 — configs from a newer build are refused.** `version` was a field nothing read; with
`ignoreUnknownKeys` a v2 file parsed *successfully* as a degraded v1. `GameRemapConfig.parse`
returns `Success`/`TooNew`/`Malformed`, `RemapSession` logs the reason, and the controls screen
says so on screen and warns that saving will overwrite.

Two existing tests asserted the opposite and were reversed deliberately, not deleted — the reason
is written into them. Build 78's unit tests failed on exactly this, which is the test suite doing
its job.

**5.3 — release build. Smaller than PLAN.md assumes.** The plan says to re-test OneDrive sign-in
on the release APK because "MSAL is registered against the release signature". But
`lemuroid-app/build.gradle.kts` gives the **debug** build type `signingConfig =
signingConfigs["release"]`, so both APKs carry the same signature and the same hash, and share one
applicationId. One Azure registration covers both, and they install over each other without wiping
data. The signature premise is void.

What is genuinely untested is `isMinifyEnabled = true`: only the release APK goes through R8.
`proguard-rules.pro` does carry the kotlinx.serialization keeps, and the OneDrive client parses
with `org.json` rather than reflection, so the exposure is small. So 5.3 reduces to: install the
release APK over the debug one, confirm sign-in and a remap still work. No uninstall, no re-scan.

**Sequencing decision (2026-08-03):** polish first, then 5.3, then Gate 9. 5.3 certifies the
shipping form of the app, and the polish list changes what the app is — the rename and the new
icon in particular should be present in whatever gets certified.

## Polish list — agreed 2026-08-03, not yet started

Merged with backlog B1 and B2a.

1. **Snap rows** on Home, Favorites and Systems, so a row is whole or absent rather than clipped.
2. **Lemuroid → RetroFork** everywhere user-visible (info button, factory reset text, others).
3. **No button should exit the app.** B and Home both quit from the library today. This is B1's
   first slice.
4. **New icon.**
5. **B1** — Home opens Settings from the library.
6. **B2a** — full controller navigation. De-risked at Gate 8: focus, focus visuals and directional
   key handling all worked first try on the inset slider, the first focusable control the mobile
   UI has ever had.

### Done 2026-08-03 (builds 81–82): items 1, 2, 3, 5

**1 — row snapping.** Home was a scrolling `Column`, which has no rows to snap to, so it is now a
`LazyColumn` with each section as an item; Favorites and Systems already had grids. All three
settle the top row flush with the top after a scroll.

> Built as a **post-fling settle**, not a `SnapFlingBehavior`. The snapping APIs for grids moved
> between Compose Foundation versions and this project cannot compile locally, so a wrong guess
> costs a thirteen-minute round trip to discover. `animateScrollToItem` and `firstVisibleItem*`
> have been stable throughout. Rounds to the nearer edge so a small drag springs back rather than
> stealing a row still being read.

**2 — Lemuroid → RetroFork.** All ten occurrences in the default strings file, not just the two
that were noticed: the word also appears in the loader error, the FAQ behind the info button, and
the incompatible-state message. Values only; no string names change and no code reads these
literals. The app label was already RetroFork via the `lemuroid_name` resValue.

Translations deliberately untouched — 245 occurrences across twenty-odd locales that this phone
will never render, and rewriting them would multiply the divergence from upstream for no visible
benefit.

**3 and 5 — no pad button leaves the app.** Two different causes: Home (`BUTTON_MODE`) was simply
unhandled outside a game and fell through to the framework, while B arrives as `KEYCODE_BACK` from
the pad, which finishes the activity at the root of the back stack. Home now toggles Settings —
symmetric with its in-game behaviour — and back pops or does nothing. Both halves of each press
are swallowed; consuming only the down is what made Home close the menu the instant it opened at
Gate 6.

Scoped to events from a gamepad: the phone's own back gesture still leaves the app, because that
is the one exit every Android user relies on.

**4 — icon (build 84).** A portrait handheld: orange screen up top, D-pad below, a git-fork glyph
faint on the screen. The silhouette is the app's own thesis and survives 48px; the fork says what
the project literally is rather than punning on the name.

Two variants, switchable at **Settings → General → App icon**, default *Dark*:

- **Dark** — light device on a dark frame.
- **Light** — dark device on a light frame.

Android has no API for changing an app icon; it has `activity-alias`. The launcher entry moved off
`MainActivity` onto two aliases with exactly one enabled. **`MainActivity` must not keep a LAUNCHER
filter** or the app appears twice. `LauncherIcon.apply` enables the new alias *before* disabling
the old — the other order leaves a moment with no launcher entry, which some launchers read as an
uninstall. Expect the icon to blink while the launcher redraws.

The setting reads the enabled alias rather than a preference: the alias *is* the state, and a
stored copy could drift after a reinstall and then lie about the home screen.

Resources are generated (`scratchpad/gen_icons.py`, kept out of the repo) — vector foregrounds with
gradients, a knocked-out monochrome layer for themed icons, raster mipmaps for API 23–25.

**`docs/icon.svg` is the square icon and `docs/icon-rounded.svg` the README's**, each with a PNG: the dark icon, cropped
to the middle 72 of its 108 as a phone shows it. They are copies of the shapes and colors in `tools/gen_icons.py`; if the icon changes, change them too.

A warm/cool "two plastics" nudge was drawn and **declined** — the human preferred the symmetry of
one grey inverted.

**Remaining polish:** item 6 (B2a). Possibly largely covered by items 3 and 5; what is likely still
missing is focus visuals on the game cards and `BUTTON_A` mapped to activation, since Compose only
treats Enter and `DPAD_CENTER` as a click.

## Raised, not scheduled: switchable app palette

The human asked what it would take for the *app* to carry the same two palettes as the icon.
Findings, so this is not re-derived later:

- **`LemuroidTheme.kt:83` enables dynamic colour on Android 12+**, so on any modern phone the app's
  colours come from the wallpaper and the hand-authored `LightColorScheme`/`DarkColorScheme` are
  dead code.
- **`AppTheme(darkTheme = true)` is the default and none of the six call sites override it**, so
  the app is hard-wired dark on top of that.
- `MainActivity` hardcodes `SystemBarStyle.dark(...)`; a light theme needs that to follow or the
  status-bar icons come out white-on-white.

Shape of the work: a Light/Dark toggle read *inside* `AppTheme` is one build. Making it look like
the icons means replacing Material's stock purple with amber-primary schemes (~28 roles each),
generated from the amber seed rather than hand-picked. Coupling it to the icon choice is then
trivial. **The real decision is that dynamic colour has to go or become one option among several.**

**Known-good commit: `6cb38cd8` (build 84)** — everything through the switchable launcher icon,
CI green on lint, tests and the APK. If the theme work goes wrong, that is the commit to get back
to. A tag was attempted and the git proxy refused it, so the SHA is recorded here instead;
`build.yml` has `workflow_dispatch`, so any ref can be rebuilt on demand, and build 84's APK
artifact stays on its Actions run for the retention period.

### Step one, built 2026-08-04: Follow system / Light / Dark

- `ThemeMode` + `rememberThemeMode()`, live in both directions via a preference change listener —
  the same pattern as the clip-on inset, and for the same reason.
- `AppTheme` reads the mode **itself** rather than taking it as a parameter, so all six activities
  that wrap their content in `AppTheme { }` pick it up without changing a line.
- `SystemBarIcons` sets `isAppearanceLightStatusBars` from the theme. Without it a light theme gets
  white icons on a white bar. It runs after `MainActivity`'s `SystemBarStyle.dark(...)` and
  overrides it, and re-runs on change — so no activity recreation, no losing your place.
- **Default is `DARK`**, not `SYSTEM`. Conventional platform behaviour would be to follow the
  system, but that would silently repaint the app on upgrade for anyone whose phone is in light
  mode. A default should not change how a working app looks.
- Kept separate from the launcher icon by request. They are a matched pair by design, not by rule.

### Step two, built 2026-08-04: the amber palette

- **`tools/gen_palette.py` generates all sixty values** from the icon's amber (#FFB52E, hue 77) —
  six Material tonal palettes, tones taken as L\* in CIELAB, chroma reduced until each stop is
  inside sRGB. Generated rather than hand-picked because thirty values per scheme is exactly how a
  theme ends up with one container subtly the wrong side of legible.
- The neutrals come out **warm** because the seed is warm — light surface `#FFFCF8`, dark surface
  `#1F1B16` — which is what makes the light theme read as bone rather than white, and ties it to
  the icon without anyone having matched a swatch by hand.
- Written to **four** places: `Color.kt` in the `debug` and `release` source sets (upstream keeps
  them there, oddly) and `material-colors.xml` in `main` and `debug`, since the XML activity themes
  read their own copies.
- **Dynamic colour is now opt-in**, "Use wallpaper colours" in Settings → General, default off,
  hidden below Android 12. Kept rather than deleted: preferring apps to match the wallpaper is a
  real taste, and removing the option would be taking something away.
- **Default theme is now `SYSTEM`**, changed once the light theme had been seen on a phone.

### Step three, builds 88–89: two real bugs found by looking

- **Lavender bar over a cream page, in both themes.** `lightColorScheme`/`darkColorScheme`
  substitute Material's own **baseline purple** for any role a scheme leaves unset. This one set
  the ~28 legacy roles and none of the five `surfaceContainer*` roles, nor `surfaceDim`/
  `surfaceBright`. `MainTopBar` takes its colour from `BottomAppBarDefaults.containerColor`, which
  resolves to `surfaceContainer` — so the bar was drawn from stock Material while everything below
  it came from ours. Present all along; invisible while dynamic colour made everything purple.
  All 36 roles are now generated.
- **Amber too weak, for physical reasons.** Material puts light-mode `primary` at tone 40, and
  yellow at tone 40 is brown — that hue cannot hold chroma at low lightness, so the gamut clamp
  was quietly desaturating it into mud. Fixed by chroma 48 → 72 and lifting light primary to tone
  50: `#7F5605` → `#A06D01`, still ~5:1 on cream so the card titles stay legible. That contrast
  floor is the limit on pushing further, since `primary` is used as *text* there as well as a fill.
- **Icon greys warmed to the app's ramp.** Drawn neutral when the app had no palette to match;
  once the app's neutrals became warm (Material derives them from the seed hue) the icon read cool
  and blue beside it. Both variants now come off the same ramp. Still one grey inverted — not the
  two-materials pairing, which was drawn and declined.
- **The old Lemuroid icon survived upgrades.** The launcher reads the activity-alias icon, but the
  package installer, Settings → Apps, notifications, the share sheet and the recents header all
  read `<application android:icon>`, which was still `@mipmap/lemuroid_launcher`. Now
  `ic_retrofork_dark`; old resources removed. **It cannot follow the alias** — the system resolves
  it outside the app — so it is pinned to the default variant.

Both generators live in `tools/` (`gen_palette.py`, `gen_icons.py`) rather than a scratch
directory, since regenerating these turned out to recur.

### Controller battery: answered, and the answer is no

`ControllerDiagnostics` was added to Diagnostics before any indicator was drawn, precisely to
settle this cheaply. On the Pocket Taco it reports **"not reported by this pad"** — the pad does
not advertise battery over HID, so `InputDevice.getBatteryState()` has nothing to return and an
indicator would always be empty. **Dropped.** The diagnostics stay, since they also print name,
vendor, product and descriptor, which is useful whenever a new pad appears.

### Row snapping: settle replaced by a real fling behaviour

The post-fling settle was reported as "moves, then moves a little", and that judder was **inherent
to the approach rather than a bug in it** — waiting for the fling to stop and then animating is two
motions by construction. Home now uses `rememberSnapFlingBehavior`, so the snap happens inside the
gesture.

**The grids lost snapping entirely.** Snapping suits *sections* — the original complaint was
Discover sitting half-visible under Recents — and fights a uniform grid, which is what made the
Systems screen bounce off its second row. Favorites and Systems scroll freely again.

### Gameplay staying dark is correct

`LemuroidMaterialTheme.Game` sets `android:windowBackground` and both system bars to **black** in
XML, so the gameplay screen ignores the Compose theme entirely. That is right — a light surround
around a running game would be wrong, and it is upstream behaviour worth keeping.

The in-game *menu* is a different case: its window is transparent with a 0.75 dim over the game,
but the panel itself is a Compose `Surface` and does follow the theme. If the panel looked dark in
light mode, that is worth a second look; if what looked dark was the dimmed backdrop, that is the
design.

Still to do after that: **5.3**, then **[HUMAN GATE 9]** scaled to the systems actually in use.

### Build 96 on device — what the human reported

Green and published, all three jobs. Results:

- **Scrolling** — "pretty good now". One thing left: the list still will not travel far enough to
  reveal its own top and bottom padding (top on Home, both on Systems). **Parked at the human's
  request** — they had layout thoughts coming and did not want it fixed twice. Working hypothesis,
  stated to them: `rememberSnapFlingBehavior` settles on *item* boundaries and the padding lives
  outside those, so the snap has nowhere to land that would show it.
- **Controller buttons page** scrolls, and the **L1/L2 swap works**.
- **In-game menu height** matches the rest of the app.
- **300 dp** inset default confirmed good.
- **Battery** — dropped, see above.

## Settings and library reformat (2026-08-04)

Asked for by the human as a layout change, not a behavioural one.

**Settings page.** "ROMs" is now **"ROMs and saves"**, holding, in order: ROM directory, ROM
rescan (or Stop while scanning), **Autosave state**, **Cloud saves**. The last two moved in — the
first from General, the second from Miscellaneous — on the reasoning that where the games live and
where their saves go are two halves of one question. "General" became **"Visual"**.

One trap worth recording: `settings_category_general` is **shared** with the Advanced page, where
"General" is still the right word. Renaming the string in place would have silently retitled a
group on another screen, so the visual group got its own `settings_category_visual` instead.

**Library.** The top bar keeps Info and gains **Search**; the bottom bar keeps Home, Favorites and
Systems and gains **Settings** in the fourth slot. The manual **cloud-sync button is gone** and did
not move anywhere — sync runs itself, and the one place worth pushing it by hand is the Cloud saves
page, which is now the last row of the ROMs and saves section.

`MainRoute.showBottomNavigation` was **removed** rather than flipped. It existed only so the
settings pages could hide the bar, which was defensible while settings was a top-bar button and is
not once settings *is* one of the four destinations — the bar now stays the whole way down, exactly
as `SYSTEM_GAMES` already did under `SYSTEMS`. Leaving a flag that every route sets the same way
would have been a lie in the code.

Search is still a route (`MainRoute.SEARCH`); it is just reached from the top bar now instead of
the bottom, and the search field still takes over the title when you are on it. The search action
hides itself there, since it would only lead back to where you are.

## One Library (2026-08-04)

Home, Favorites and Systems collapsed into a single scrolling screen called **Library**. Rows, in
order: **Favorites**, **Recents**, then **one row per system, alphabetical**. Discover is gone.

Chosen from four options put to the human. The others were a single Systems carousel (cheap, but an
index drawn as a carousel is the wrong shape for an index), a system-filter chip strip (costs no
vertical space, but it is a *mode*, and invisible state has caused three bugs on this project
already), and the systems grid inlined at the foot of the list (a tall block at the bottom of a
screen that already cannot scroll to its own edges). Rows won partly on their own merits and partly
because a row is the best possible shape for a D-pad — left/right within, up/down between — which
matters for B2a.

**System rows are uncapped**, unlike the two shelves above them. Favorites and Recents are
summaries capped at `CAROUSEL_MAX_ITEMS`, and that is fine because every game they show also
appears in its system's row further down. The system rows *are* the library; capping them would put
most of a collection out of reach of anything but search. No "show all" affordance and no per-system
grid — the human's call, on the grounds that search covers the rest.

That needed a new DAO query, `selectAllAsFlow()`. Deliberately not paged: meta-system grouping has
to see every game before it knows what the rows are, so paging would buy nothing, and the rows are
uncapped anyway. It does hold the game table in memory — kilobytes for a personal collection, and
the cards still render lazily.

Alphabetical **by display name, not system id**, so "Game Boy Color" sorts under G rather than
wherever `gbc` would have landed. The human's reasoning for alphabetical over
most-recently-played: Favorites and Recents already answer "what do I want right now", so the rows
below them only need to be findable.

**Deleted, because nothing could reach them any more:** the mobile `FavoritesScreen`,
`MetaSystemScreen`, `GamesScreen` and their view models, plus `LemuroidSystemCard` and
`LemuroidSystemImage`. The leanback/TV variant has its own copies of all of this and is untouched —
`MetaSystemInfo`, `selectFavorites`, `selectBySystem` and `system_grid_details` all still have TV
callers, so they stayed.

**Renames are string-only.** `title_home` now reads "Library"; the route, the package and the
composables are still called Home. Same rule the human set for the Lemuroid → RetroFork rename:
change what is visible, leave the code names alone.

**Two-item bottom bar: fine.** Confirmed on build 98. The human says they will "come back to this
in a fun way soon".

### Build 98 follow-ups

**~100dp of blank cream above Favorites.** Five notification cards each sat in an unconditional
`item { AnimatedVisibility(...) }`, and a hidden card is still an item: the column's 16dp
`spacedBy` fired between all five of them plus the 16dp top padding. Fixed by emitting the item
only when the card has something to say. The Favorites and Recents shelves had the same latent bug
— `HomeRow` returns early when its list is empty, which makes a zero-height item that still gets
16dp under it — so those are conditional now too. Cost: the cards no longer fade in. They change on
resume, once, in response to a permission grant; the animation was not worth 100dp of dead screen.

**System rows now go oldest console first**, replacing alphabetical. That needed a `releaseYear` on
`MetaSystemID` — added as a *property*, deliberately not as a reordering of the enum entries,
because `MetaSystemID.color()` derives each system's colour from its `ordinal` and shuffling the
declarations would have repainted every system card. Years are first release anywhere rather than
first release in any one territory (the Famicom's 1983, not the NES's 1985). Arcade has no launch
date to quote and is dated 1972, which puts a category spanning the whole history at the front.
Title breaks ties so that the DS and the PSP, both 2004, cannot swap places between reads.

**Top bar:** search and info swapped, search first. On any settings page both give up the slot to
the installed version — searching or asking for help from inside settings makes no sense, and the
build number is what you actually want to read off a settings page. The build stamp that used to
sit at the foot of the library is gone; `home_build_stamp` became `settings_version`.

## The bottom bar is a controller (2026-08-04)

The "fun way" the human had in mind for a two-item navigation bar: **a D-pad on the left and the
settings gear on the right is a controller's face.** Two destinations stopped being a shortage and
became the point.

- **Library's icon is a D-pad**, filled when selected and hollow when not, so it keeps the
  selected/unselected pairing every other destination has. A D-pad turns out to have a perfectly
  good outline form, which is what made the pairing possible — that was an open question when the
  idea was first drawn.
- **The app icon gains a face button** to the right of the D-pad it already had, in both the light
  and the dark variant. The D-pad moved left to make room: across the device's 42 units of width it
  is now 6 margin, 15 of D-pad, 7 of gap, 8 of button, 6 margin.

**Rounder gears: drawn, declined.** The human asked whether the gear could be rounder or sit inside
a circle. Four were mocked up — arcs instead of tooth flats at eight and six teeth, twelve shallow
nicks, and a button ring with a small cog inside. None were liked, and the stock gear stays. Worth
recording that the ring version does not survive 30px whatever the parameters: anything inside the
ring has to halve in size, and a cog at that scale reads as a wheel.

`RetroForkIcons` holds the two D-pads as hand-built `ImageVector`s rather than vector drawables,
because the navigation destinations hold their icons as enum constants and `vectorResource` is
composable — an XML asset would have forced every call site to become one. The geometry was
rendered to PNG and checked by eye before pushing, since a malformed path is exactly the kind of
bug CI cannot catch.

**Build 100 failed on it: "Unresolved reference 'path'".** `path` is a *top-level extension* on
`ImageVector.Builder`, not a member, so it does not arrive with the `ImageVector` import — the
third time an unimported extension has cost a build, after `WindowInsets.systemBars` at 95.

The diagnosis is worth keeping because the network could not settle it: `dl.google.com` is blocked
by the agent proxy and `ImageVector.kt` has moved out of `ui-graphics` in `androidx-main`, so
neither the artifact nor the source was reachable. What settled it was the error's own shape —
`ImageVector.Builder(...)` on the line below compiled without complaint, so the receiver type
resolved and only the call on it did not, which a member function cannot do. `PathBuilder`'s
`arcToRelative(a, b, theta, isMoreThanHalf, isPositiveArc, dx1, dy1)` *was* verifiable from the
androidx source and matches what the file calls.

### A raster-icon bug found on the way

Regenerating the legacy API 23–25 launcher icons produced **byte-identical** output, which was the
tell: the change should have been visible. Opening one showed why — every raster icon has been
truncated to its top 55% since it was first generated. This headless Chromium's viewport comes out
87px shorter than `--window-size`, and it paints only the viewport, so a 192px icon was rendered
into 105px of page and the rest came out transparent.

The generator now renders tall and crops the top `px` rows, which is robust to whatever the
overhead happens to be, and **fails loudly** if the crop is not fully opaque rather than writing a
truncated icon again. Adaptive icons (API 26+) were never affected — they are vectors — so this was
invisible on any modern phone, including the human's.

## Amber, and the icon's design language in the app (2026-08-04)

An audit prompted by the human asking why the icon and the app do not feel like the same thing.
The finding: **amber appeared in exactly one place in the entire app** — the selected navigation
pill — while the icon is amber-dominant, its screen being the largest single field in it.

Three of five proposed changes were taken.

**Section titles are amber.** `labelLarge` in `primary`, matching what the settings page already
does for its group titles — which is why the human's reaction was "mimics settings, which is
good". Amber now runs the length of the library at the rhythm of the rows.

**Missing cover art is the icon's screen.** This one was worse than first described: upstream's
fallback is a `TextDrawable` over `ColorUtils.randomColor(title)`, so a shelf of coverless games
came out teal, purple and pink — the one part of the app that could never be RetroFork's colour.
It now draws the icon's screen gradient with the initials in a darker amber. `TextDrawable` grew a
second fill colour and a text colour to do it; nothing else used the class, so there was no reason
to add another one. The TV channel's remote fallback URL follows the same colours.

**The splash screen is the icon's own background.** There was no splash configuration at all, and
`LemuroidMaterialTheme` extends `Theme.Material3.Dark` — so the system was drawing the icon over a
near-black window background and then opening a cream app. `windowSplashScreenBackground` now
points at `ic_retrofork_splash`, which is the light icon background in `values/` and the dark one
in `values-night/`. It follows the *system* rather than the in-app theme setting, and it has to:
the splash is drawn from the XML theme before the app has read any preference of its own.

Two were declined. Amber as a *line* on the navigation pill's D-pad read as lower contrast rather
than more branded. The fork glyph in the empty view was superseded by the watermark question below.

### The fork watermark: single mark, over my objection, on a testable hypothesis

The human asked for "a subtle fork that persists in the library background". Drawn as a single
mark twice — large and centred, and cropped into a corner — and on a still screenshot both read as
a smudge, because the game cards are opaque and cover most of the glyph. A repeating texture was
mocked as the alternative and did survive being partly covered.

**The human chose the single centred mark anyway, with a reason: it should read better while
scrolling.** That is a fair bet and a screenshot cannot test it — a fixed mark with content sliding
over it reveals itself progressively, which is exactly what a still frame cannot show. Built as
asked. `ForkMark` sits behind the `LazyColumn`, fixed, at 0.44 of the width — what the fork spans
across the icon's screen, so the mark is the same size relative to its container in both places —
and the same composable stands alone in the empty view at a higher alpha, since with nothing behind
it watermark weight would read as a rendering fault.

The glyph comes out of `tools/gen_icons.py` as `ic_retrofork_fork.xml`, generated from the same
coordinates as the icon's own fork so the two cannot drift. Its viewport is cropped to the glyph's
bounding box with a `<group>` translating it back to the origin, which is the only way to trim a
vector drawable — there is no `viewBox` offset in the format.

### Splash handoff, tier one

Of the two tiers put to the human, tier one: the icon grows and fades while the library, already
laid out underneath, comes up from 0.96. `setOnExitAnimationListener` means the system holds the
splash until `remove()` is called, so the activity owns the handoff. 320ms, matched on both sides.

Android 12+ for the splash half; the Compose entrance runs unconditionally, because on Android 11
and below it is just a short fade-in on cold start, which beats the hard cut it replaces.

**Tier two — the icon's D-pad and button flying down to become the navigation bar's D-pad and
gear — is deferred, not rejected.** It needs a custom overlay drawing both glyphs and animating
them to the bar's coordinates, and those coordinates move with the clip-on inset. Worth revisiting
once tier one has been seen on device.

#### Tier one on device: "starts to grow then jumps to app"

Two causes, both fixed.

**The curve was backwards.** An `AccelerateInterpolator` holds the splash near-opaque for most of
its length and then drops it all at once, which is precisely what "starts to grow then jumps"
describes. `DecelerateInterpolator` puts the movement at the front and lets it settle, and 320ms
went to 500ms so there is something to follow.

**The two halves never overlapped.** The library's entrance was keyed on first composition — but
composition happens *while the splash is still up*, so the library had finished appearing behind
it and the splash was then vanishing off an already-settled screen. It is keyed on the exit
listener now, so the icon grows out while the library comes up underneath. A 1500ms timeout
releases the entrance anyway if the listener never arrives, because the failure mode otherwise is
an app that stays invisible.

### The empty library fought the fork

Reported with a screenshot: the "Select ROMs directory" card sat squarely over the fork. It is now
a bare centred **Select ROM Directory** button, no title and no explanatory paragraph — the button
sits above the fork rather than on it, and with no games there is nothing else on screen for the
sentence to explain. `home_empty_title` and `home_empty_message` are left in place, translated into
twenty locales, rather than removing a default that every one of those files overrides.

**The fork itself reads fine while scrolling** — the human's hypothesis was right and the still
screenshot was the misleading evidence.

### Search gets the same mark

The fork now sits behind the search screen at the library's weight and in the library's place, and
**outside** the `AnimatedContent` — so it holds still while suggestions give way to a spinner and
then to results, rather than fading out and back with each state. `LemuroidEmptyView` gave up its
own stronger fork at the same time: its only remaining caller is search, which now has one behind
the whole screen, and two forks at two strengths is one too many.

### Row snapping: to the edge you are travelling towards

Foundation's `rememberSnapFlingBehavior` snaps to the same edge whichever way you came, which left
the row you were chasing half off the bottom on the way down. `EdgeSnapFlingBehavior` snaps a row's
bottom to the bottom of the screen going down and a row's top to the top going up.

**Hand-rolled rather than configured**, and that was a deliberate call: `SnapLayoutInfoProvider`
takes a `positionInLayout` lambda in the Compose version pinned here and a `SnapPosition` in the
one `androidx-main` documents, `dl.google.com` is blocked by the proxy, and Maven Central does not
mirror androidx — so the signature could not be verified, and an unverifiable signature is a build
wasted. `FlingBehavior`, `ScrollScope.scrollBy` and `LazyListLayoutInfo` have all been stable for
years.

What *was* verified from androidx source: **positive velocity means forward**, towards later rows.
Foundation's own snapping gives its scroll offset the sign of the velocity and maps its "next item"
to the positive-offset bound, which settles it. That sign is the one thing in this file that could
not be reasoned out from first principles.

Still one motion, not two: the target is computed before anything moves and animated to directly.
The settle-afterwards approach is what read as "moves, then moves a little" the first time.

### Splash: more overlap

The fade and the growth now have **separate durations** — 300ms and 520ms — so the splash clears
early and the icon carries on growing out through a screen that is already showing the library
rising underneath. The library's own entrance went to 900ms so it is still arriving while that
happens. Durations are set per animator and never on the `AnimatorSet`, whose own duration would
override its children's and collapse the two back into one length.

## The library becomes the screen (2026-08-05)

**Row order is by generation, not by year.** 8-bits, then 16-bits, then 32s, then 64s, oldest
first inside each; title is the last tie-break so same-generation, same-year systems cannot swap
places between reads. `bits` is the number a machine was *sold* as rather than the width of its
CPU — the TurboGrafx-16 and the Lynx both ran 8-bit processors behind 16-bit graphics and were
marketed on the larger number, which is the one anyone remembers them by. Arcade sits with the
8-bits, spanning as it does the whole history; DOS with its 16-bit x86 contemporaries.

This is deliberately **not** chronology: the Nintendo 64 sorts after the DS and the PSP, both
32-bit machines released years later. Inherent in sorting by bit width, and the point of it.

An earlier pass had dated the Game Boy Color to 1989 with the rest of the Game Boy line rather than
its own 1998; that reasoning is moot under generation ordering but the date is still right, and
still what puts it above the Advance.

**The library background is amber.** The structural idea, and the reason it is worth doing at all:
the icon is a handheld, so the bars keep the colour of the device's body and the content takes the
colour of the display set into it. The app becomes the thing on its own icon.

Implemented as `primaryContainer` rather than a new colour resource, which answers the human's
question — *can the same hue serve light and dark?* — by construction. `gen_palette.py` derives
every role from hue 77, so `primaryContainer` is already `#FFDDB2` light and `#614000` dark: one
hue, two tones. The section titles moved from `primary` to `onPrimaryContainer` for the same
reason — `primary` was a *tint of* the new background rather than a colour on it. The fork mark
went from 0.07 to 0.10, having nearly vanished against amber.

**The navigation bar is a controller's face.** Both destinations sit in a round well drawn inside
the item's own icon slot, because `NavigationBarItem`'s indicator only exists while its item is
selected and this has to be there either way — it is moulding, not highlight. Labels are gone,
which is also what lets the item centre its icon.

**No lit state**, chosen from a mockup pair. The amber-filled well was drawn and declined; the two
plain wells read more like hardware. Nothing now marks which destination is current beyond
Material's own slight icon-colour difference, which is acceptable because the top bar names the
screen anyway. In dark mode `surfaceContainerHighest` sits *above* the bar rather than below it, so
the well will read as a raised disc rather than a recess — unavoidable when the bar is already
nearly black, and it still reads as a distinct button.

### Build 109 on device

**Snapping "works great"** — directional edge snapping confirmed. Closes an item open since the
first attempt at row snapping.

**The two ambers did not match.** Seen side by side with the launcher icon, `primaryContainer` was
plainly the paler of the two. `IconScreen` now holds the icon's own values — `#FFB52E` to `#F2900C`,
the same gradient and the same top-to-bottom fall as `tools/gen_icons.py` draws on the screen — and
the library takes that. Dark is the same gradient turned down (`#7A5200` to `#5E3B00`) rather than a
different colour, which is what a backlit screen does in the dark; running the icon's full
brightness in dark mode would defeat dark mode, and it is the hue and the fall that carry the
resemblance.

Whether the theme is dark is read from `colorScheme.surface.red` rather than
`isSystemInDarkTheme()`, because the app has its own Follow system / Light / Dark setting and this
has to agree with whichever of those won.

**Search takes the same screen**, and `LemuroidGameListRow` went transparent to let it. Those rows
are full-width and were opaque `Surface`, so a page of results painted the whole background out
again — the amber and the fork would only have shown below the last result.

**Splash shortened again**: fade 300→160, growth 520→420, entrance 900→620. Worth recording what
these numbers cannot reach: *when* the handoff begins is the system's call, made when the app's
first frame is ready. All the constants control is how quickly it is over once it starts.

### Lighter, and the mark engraved rather than lit

Both ambers were too heavy on device. Mocked at three steps lighter per theme by shifting each
background pixel by the difference between the old gradient and the new — which takes the fork
watermark with it instead of stranding it at the old tone — and the human picked **light a**
(`#FFCB69` → `#FCB24A`) and **dark c** (`#C8902C` → `#AA741C`).

Note what that gives up: the icon-match this colour was originally chosen for. The resemblance now
rests on the hue and the top-to-bottom fall, not on the values being equal. Dark is also
deliberately *lighter* than a dark theme's surface, on the grounds that a lit screen set into a
dark body should not be the same brightness as the body.

**The fork is darker than the background in both themes now**, which is how the icon draws it — a
deeper amber over the screen, never a lighter one. The dark theme had been tinting it with
`primary`, a *bright* amber there, so the mark came out lighter than what it sat on. Alpha went
0.10 → 0.14 to hold the same visibility against the lighter backgrounds.

**Section titles went near-black in both themes** for the same reason. They were
`onPrimaryContainer`, which is a pale amber in the dark theme: fine over the deep brown the
background used to be, washed out over the light amber it is now.

### The splash falls into its own screen

Third attempt, and the first two failed for the same reason stated two different ways: the fade was
never the *last* part of the motion. Attempt one accelerated it, which holds the splash opaque and
then drops it all at once. Attempt two — reacting to "start the transition sooner" — gave the fade a
**shorter duration than the growth**, so the splash was gone by 38% and the rest of the growth
happened behind an already-invisible view. That is worse, not better, and it should have been
obvious when it was written.

**The design the human asked for:** the icon keeps growing until the fork moulded into its screen
is about the size of the fork behind the library, then fades. It works because the icon's screen is
painted the same amber the library is, so the dissolve happens between two things that already look
alike — the screen you were looking at becomes the screen you are in.

Three details it needs:

- **The zoom is measured, not guessed.** Both forks are a known fraction of what contains them —
  15.9 of the icon's 108 units, `FORK_WIDTH_FRACTION` of the library's width — so the scale is the
  ratio of those two, taken off `iconView.width` at runtime because how large the system draws a
  splash icon is the system's business and has changed between releases. Clamped to 1.5–6.
- **It pivots on the screen, not the icon.** The screen is centred on y=42.5 of 108, above the
  icon's own centre, so scaling about the default pivot would have sent it climbing off the top of
  the display.
- **`clipChildren = false`** on the splash view and the icon's parent. Without it a 3–4× zoom reads
  as the drawable being cropped rather than as the icon coming closer.

The library's entrance lost its fade and kept only its scale. Fading both at once would have shown
the window background through the pair of them at the crossover.

### Lining the two forks up

Reported from a mid-transition screenshot, which is the only frame that shows both forks at once
and was worth more than any description: the icon's fork sat about a hundred pixels above the
library's.

The cause is that the two are centred on different things. The splash centres its icon on the
**display**; the library centres its fork on the **content area**, which is what is left once the
top bar and the navigation bar have taken their share. Pivoting the zoom on the icon's screen kept
the fork where it started rather than moving it to where it needed to be.

Now the icon is translated so its fork sits on the library's fork *before* the zoom starts, and the
zoom pivots on the fork itself — so the fork does not travel at all, it only grows. The target is
computed from `currentWindowMetrics` plus Material's own bar heights.

Known limitation, deliberate: this ignores the clip-on pad inset, which lifts the whole scaffold
and the fork with it. Accounting for it would mean reading a preference and probing input devices
from the splash handler to shave one frame of a dissolve.

### The empty-library button on amber

`OutlinedButton` takes its label from `primary` and its ring from `outline`. On the amber screen
that is a washed-out amber label inside an invisible grey ring — and worse in dark, where `primary`
is a *bright* amber sitting on a mid one. Both now come from `IconScreen.onScreenColour()`, the
same near-black the section titles use, so the one thing to do on an empty screen is the clearest
thing on it.

### STOPPED: the icon fork will not line up (two attempts)

**Attempt 1** (build 112) pivoted the zoom on the icon's screen. Reported "a bit higher than the
app fork". **Attempt 2** (build 113) translated the icon so its fork sat on the library's fork
before zooming, and pivoted on the fork. Reported **"splash looks same"**. Per the autonomy
contract, stopping here rather than guessing a third time.

**The hypothesis that fits every observation.** Both attempts assume the fork sits at 43/108 of
`iconView`'s height — that is where `gen_icons.py` draws it on the icon's own grid, and it holds
only if the system maps the full 108-unit viewport onto the view's bounds. If it instead maps the
*safe zone* (72/108) or the *mask circle* (66/108) onto those bounds, as an adaptive icon would
normally be scaled, the true fraction is about 0.34 rather than 0.398.

That small error is then multiplied by the zoom. The fork ends up at
`target + (assumed − true) × height × (scale − 1)`, so a 0.06 error over ~790px of icon at 4×
becomes roughly 140px — which is the offset actually seen, and it explains why attempt 2 looked
identical to attempt 1: the pre-translation lands the fork correctly at scale 1 and the zoom then
undoes it.

Measuring the two frames could not settle it: the fork is a 62%-alpha watermark on amber in a
lossy screenshot, and the two captures are at different points in the animation.

**What would settle it, in preference order:**

1. **Remove the dependency.** Generate a splash-specific icon whose artwork is shifted so the fork
   is dead centre of the drawable. Then the fork is at 0.5 of the view under *any* centred mapping,
   the pivot is the view centre, and no assumption survives. Costs: the handheld would sit slightly
   low inside the splash icon slot, which is a visible change to what the splash looks like.
2. **Instrument.** Record `iconView`'s measured size and position, the computed target and the
   chosen scale into the Diagnostics screen, read them off the device, and correct exactly. One
   build to certainty, and it also settles whether the *scale* is right, which has never been
   verified either.
3. **Guess the constant** — 0.398 → ~0.34 on the safe-zone theory. One line, possibly right, but it
   is a third guess and would not explain itself if it worked.

### The clip-on pad, dialogs, and everything that opens on top of the app

**Reported 2026-08-05.** Nine menus were listed as not clearing the pad. The diagnosis is one
thing, not nine: `MainActivity`'s scaffold reserves the inset, and **nothing that opens in its own
window inherits that** — dialogs, modal sheets and separate activities all render over it. A list
of two options happened to fit inside what was left, which is why the theme and app-icon pickers
looked fine while the longer lists were cut off, and why this read as an arbitrary set of screens
rather than a category.

Fixed by `Modifier.clipOnPadPadding()` in `ClipOnPadInset.kt`, applied at the five places that
open outside the scaffold: `LemuroidSettingsList`, `LemuroidSettingsListMultiSelect`, the factory
reset dialog, `MainActivity`'s info dialog, `MainGameContextActions`' sheet, and
`ControllerProbeActivity`'s root. A dialog is centred in its window, so padding equal to the inset
moves it up by half of that — exactly the distance between the centre of the screen and the centre
of what is left of it.

**Two of the nine cannot be fixed from this app, and never will be:**

- **The ROM directory chooser** is the system SAF picker — `StorageFrameworkPickerLauncher` fires
  `ACTION_OPEN_DOCUMENT_TREE` and DocumentsUI, a different app, draws what appears.
- **Configure OneDrive** is a Custom Tab. `ActivateOneDriveActivity` has no UI of its own; it
  launches Chrome at the Microsoft sign-in page and waits for the redirect.

**A third, reported 2026-12-28: Pin to launcher.** The launcher draws the box that confirms it. With
a pad attached the app now says so first (`PinBehindPadQuestion`), so the pad can come off before it
opens.

All are external activities in another process. There is no inset to set and no window to pad.
Worth remembering before the next round of "this menu doesn't clear the pad": check whether the
menu is ours first.

### Cloud saves looked disconnected right after connecting

**Reported 2026-08-05, fixed same day.** After finishing OneDrive sign-in the sub-options stayed
greyed out until the user left the screen and came back — while a "signed in" toast said the
opposite.

**Cause: a race, not a stale read.** `ActivateOneDriveActivity.onResume` finishes the activity as
soon as it sees "the browser has been in front and we are back", which is how a cancelled sign-in
is detected. But the redirect arrives *through* that same resume, and `completeAuthorization`
redeems it on a scope of its own — so the activity finished while the token exchange was still in
flight. The settings screen underneath resumed, ran its `ON_RESUME` refresh, read
`isConfigured() == false`, and had nothing left to tell it otherwise when the tokens landed a
moment later.

Two changes, either of which would have been enough, both worth having:

- `SaveSyncManager.configurationKeys()` — a new open method, overridden in the free flavour to
  return OneDrive's refresh-token and account keys — lets `SaveSyncSettingsViewModel` watch the
  preferences that decide the answer instead of sampling them at moments that happen to be
  convenient. Harmony-backed, so this works across processes too.
- `authorizationCompleting` in the sign-in activity, so a resume that lands mid-exchange is no
  longer mistaken for the user giving up.

Also: the screen seeded `saveSyncInProgress` with `true`, and the flow behind it is debounced, so
every visit began with the whole page greyed out for a few frames — the same look as "not
connected", on the one screen where that is the question being asked. Now seeded `false`.

**Lesson, and it is the same one as the remap configs and the notification cards: the state was
never wrong, we just looked at the wrong moment.** Watching the source of truth beats sampling it
on a lifecycle event that has no causal relationship to when it changes.

### Global pad swaps, and why they were per-game first

**Requested 2026-08-05.** The in-game controls screen has four quick swaps — D-pad drives the left
stick, D-pad drives the right stick, swap L1/L2, swap R1/R2. Three of the four are properties of
the *hardware*, not of a game: a pad with no sticks has none in any game, and shoulders that are
the wrong way round are wrong everywhere. Answering them per game meant re-answering them per ROM.

Now also in gamepad settings, backed by four preferences and read by `GlobalRemap`. Precedence is
deliberate and the two flags work differently:

- **The D-pad flags** fall back rather than override: `config?.dpadDrivesLeftStick ?: true.takeIf
  { global }`. A global "off" must stay null, not false, because null means "leave the controller
  config's own `mergeDPADAndLeftStickEvents` alone" and false would silently override the systems
  that merge by design.
- **The shoulder swaps** go in as device *defaults*, before `RemapResolver` applies the per-game
  overrides — so a game that rebinds one of those four buttons still wins. One mechanism, two ways
  in, same as the in-game version writing ordinary bindings underneath.

`RemapSession` caches the globals alongside the config and drops both in `invalidate()`, so a
change made in settings applies on the next game resume without a relaunch.

### melonDS is now the only DS core

**Requested 2026-08-05.** DeSmuME removed from `SystemID.NDS`, which made the NDS the *last*
system with a choice of cores — so the core-selection screen, its route, its viewmodel and the
settings entry that opened it all went with it. The DeSmuME deprecation card on the library went
too; there is nothing left for it to warn about.

Three things that would have broken quietly and did not:

1. **`combine` of an empty list emits nothing** — not an empty list. `CoresSelection.getSelectedCores()`
   builds one flow per configurable system, and with none left, everything downstream would simply
   never produce a value. Now short-circuits to `flowOf(emptyList())`.
2. **A stored core name outlives the core.** Anyone who had picked DeSmuME still has `desmume` in
   preferences, and `systemCoreConfigs.first { it.coreID.coreName == coreName }` throws on a list
   that no longer contains it — on the path to launching a game. Now falls back.
3. **The microphone card asked the wrong question.** It consulted the core-selection list, which
   only ever held systems with a *choice* — so with the list empty it could never appear again,
   even though melonDS is exactly the core that wants a microphone. Now asks the system directly.

`DesmumeMigrationHandler` stays: it still converts a `.dsv` save left behind by the old core so
melonDS can read it, which is the whole reason DeSmuME was kept around this long. `CoreID.DESMUME`
stays in the enum for the same reason, and the save-sync core list now filters to cores some
system actually runs on so it does not show a row with no system name in front of it.

### Face buttons now map to themselves, and why they did not

**Changed 2026-08-05 on the human's prompt: "shouldn't the controller global default to a equals
a, b equals b?"** Yes — for this pad, and the probe capture already in this file proves it.

`LemuroidInputDeviceGamePad.getDefaultBindings()` swapped A↔B and X↔Y. That was not arbitrary:
on an **Xbox-layout** pad `KEYCODE_BUTTON_A` is the *bottom* button, and the bottom button on a
SNES pad is B, so the swap preserved physical position at the cost of the printed label. It is
the right default for the pad upstream assumed.

The Pocket Taco is not that pad. See the Gate 7 note above: it is physically SNES-style and its
labels and key codes agree — the button printed A emits `KEYCODE_BUTTON_A`. Position and label
therefore want the *same* answer, and the swap inverted both: pressing the button marked A
produced SNES B.

This also retires a trap. Under the old default, binding A to `RETRO_A` was a *change* and
binding it to `RETRO_B` was the status quo — which is exactly why four correct-looking per-game
bindings once produced four invisible outcomes and cost a full Gate 7 attempt to diagnose.

Any per-game config written under the old default still wins, as per-game configs always do. If
an Xbox-layout pad is ever used with this build, the swap comes back as a fifth global switch
rather than as a default.

### The strip behind the pad is black now

**Reported 2026-08-05 with a screenshot.** Below the scaffold's clip-on inset the screen was
`#1A1B20` — a cool grey, sampled from the screenshot, and not a colour in this app's warm palette
at all. It is the window background showing through where the scaffold stops, and it read as a
seam under the navigation bar.

A `Box(fillMaxSize).background(Color.Black)` behind the scaffold fixes it without touching
`windowBackground`, which is deliberately left alone — it is what the Android 12+ splash inherits,
and forcing it black would make a light-mode launch flash dark. `ControllerProbeActivity` got the
same treatment, except there the fault was subtler: its `Surface` filled the whole window, so the
covered strip was painted `surface` — near enough to black in the dark theme to pass unnoticed,
and cream in the light one.

Black in **both** themes by request, and the reasoning is sound: that part of the screen is behind
an opaque piece of plastic, and the honest colour for a screen nobody can see is off.

### The probe could not show what it captured

**Reported 2026-08-05 with a screenshot.** With a pad attached, `ProbeScreen`'s fixed `Column`
had roughly a third of the screen to work with and the instructions alone were taller than that.
The motion toggle was cut mid-sentence and the list of presses — the entire point of the screen —
was off the bottom with no way to reach it.

Now a `LazyColumn` holding the header, the toggle and the rows, with the action buttons **pinned
below it** rather than scrolling. The pinning is not cosmetic: this activity consumes every
hardware key it can, so Close is the only way out, and a way out that can be scrolled off screen
is not one.

### Swaps moved above the button list

Same report. The four global swaps were in the General card at the foot of the gamepad settings
page, below every per-button binding. They are now their own card at the top, with the
"applies to every game" note leading the card rather than hanging off one row — matching the
in-game controls screen, where the swaps also sit above the assignable targets. The ordering
argument is that these four answer "how is this pad wired", which has to be settled before any
individual button assignment means anything.

### Triggers were the one input no remap could reach

**Reported 2026-08-05: "when I toggle the L1/L2 swap globally, L1 and L2 both do the same thing."**
Correct, and the cause explains the other half of the same report — that L2 and R2 are missing from
the per-device button list.

On this pad the triggers are **axes, not buttons**. `InputClassGamePad.AXES_MAP` turns
`AXIS_LTRIGGER`/`AXIS_BRAKE` into `KEYCODE_BUTTON_L2` and the right-hand pair into
`KEYCODE_BUTTON_R2` — but `initializeVirtualGamePadMotionsFlow` sent the result **straight to the
emulator** with `sendKeyEvent`, bypassing `remapSession.targetFor`, the device bindings and
`GlobalRemap` alike. So the swap rewired L1 → `RETRO_L2` and left the physical L2 still sending
`RETRO_L2`. Both buttons, one result. Exactly as reported.

Fixed by routing that flow through a shared `sendGamePadKey`, which applies per-game remap, then
device binding, then the key code as it arrived — the same order the key-event path uses. Kept
separate from that path rather than merged into it, because a trigger cannot be half of a shortcut
chord: it never enters `pressedKeys`.

**Why L2/R2 are absent from the button list is the same fact, and is not fixed.**
`getCustomizableKeys()` deliberately drops any key the device reports as an axis, because the
assign-by-pressing screen (`GamePadBindingActivity`) only listens for key events — it has no
`dispatchGenericMotionEvent` at all. Listing the rows without teaching that screen to capture
motion would give a row that opens a dialog nothing can satisfy. Making triggers assignable is a
separate change: motion capture in the binding activity, plus a threshold, plus care that a D-pad
hat presenting as an axis does not get captured as a trigger.

**Lesson, and it is the third time this shape has appeared:** a value that reaches the emulator by
a second path is a value no amount of correct remapping logic can govern. The remap resolves; the
other path just does not ask.

### Two screens disagreed about whether L2 exists

**Reported 2026-08-05, with screenshots showing the in-game controls screen offering L2 and R2
while the device-wide page did not.** The previous note here was wrong to treat that as
justifiable: it explained *why* the device page hid them without noticing that the other screen
does not, and inconsistency between two screens editing the same thing is the defect.

`getCustomizableKeys()` dropped any key the pad reports through `AXES_MAP`, on the grounds that
you cannot press an axis to assign it. The in-game screen lists every `RemapTarget` regardless of
hardware, so a button that was rebindable per game vanished from the page that sets the default.
The filter is gone.

What is genuinely limited, on **both** screens equally, is using the trigger *as the source* of a
binding: `GamePadBindingActivity` has no `dispatchGenericMotionEvent`, so pressing an analog
trigger while it waits for a key produces nothing. Assigning some other button to `RETRO_L2` works
fine, which is the direction that matters.

### The D-pad stopped a row short of its title

**Reported 2026-08-05 with a matched pair of screenshots — one after scrolling up on the D-pad
showing only cover art, one after the same move with a finger showing the heading.** That pair is
what identified it: two different scroll mechanisms, two different resting positions, so the fling
snapping was never involved.

Focus-driven scrolling brings the *focused card* into view, and a card's bounds stop at the card.
Arriving at a row from below therefore parked its title just above the fold. `HomeRow` now holds a
`BringIntoViewRequester` and asks for the whole row whenever anything inside it takes focus, so
the title travels with the cards.

Third time focus-driven scrolling has behaved differently from dragging on this screen — the
earlier one ate the row's content padding. Worth assuming, next time a scroll looks wrong, that
the answer depends on *which* mechanism scrolled it.

`focusGroup()` was in the first attempt and cost build 121: it lives in
`androidx.compose.foundation`, not `androidx.compose.ui.focus`. Dropped rather than re-guessed —
`onFocusChanged` reports a descendant's focus without it.

**Three builds in a row (119, 120, 121) died on imports**, which is the whole cost of having no
compiler here. The habit that would have caught all three: before importing anything not already
used somewhere in this repo, confirm the package. `grep -rn` for an existing usage settles it for
free; failing that, `raw.githubusercontent.com/androidx/androidx/androidx-main/...` is reachable
from this environment and holds the actual source — that is how `BringIntoViewRequester`'s package
and the `Modifier.bringIntoViewRequester` extension were verified rather than assumed.

### Global swaps became the baseline, per-game stores only disagreement

**Asked 2026-08-05: "should the global and/or per-game controls show when an L1/2 or R1/2 swap has
been made?"** They should, and neither did — for a *global* swap. A per-game swap was already
visible, because it is written as ordinary bindings and the target rows show effective values.
A global swap was applied in `RemapSession`, which only the running game consults, so the switch
was on, the game obeyed, and both screens that claim to list what the buttons do disagreed.

The fix was not to decorate two screens. It was to move where the swap is applied:
`InputDeviceManager.getBindingsFlow` now lays the global shoulder swaps over the stored
preference, reactively, from the same four preference keys. That flow is what gamepad settings,
the in-game controls screen and the emulator already read, so all three agree by construction
rather than by three separate pieces of display code staying in sync.

Two deliberate details:

- **Laid on top, never written in.** `getCurrentBindings` stays raw because `updateBinding` reads
  it, adds one entry and writes the lot back — a swapped view there would bake the global setting
  into the stored preference and outlive the switch. `getEffectiveBindings` is the display variant,
  and the in-game screen uses it.
- **`RemapSession` no longer applies the swap at all.** It arrives already folded into
  `deviceDefaults`. Applying it twice would have been harmless but would have left two places to
  keep honest.

**Inheritance, which is what makes a global reset behave.** All four per-game switches now show
`per-game ?: global`, and writing one stores *nothing* when it agrees with global. So:

- Per-game Reset returns a game to the global answer, not to bare identity.
- Turning a global switch off undoes it everywhere at once, because no game ever recorded it.
- A game that deliberately differs from global stores that disagreement and keeps it. For the
  shoulder pairs, disagreement is written the identity way round on purpose — absence means
  inherit, so "not swapped while global says swapped" has to be stated explicitly.
- The D-pad flags work the same way, `null` meaning inherit, which is what they already stored.

One thing this does not do: a per-game swap set under the *old* model is still a stored binding,
so it survives a global reset. That is arguably right — it was an explicit per-game choice — but
it is worth knowing that pre-existing configs behave differently from ones written from now on.

**The general shape, third time it has come up in this project:** when two views of the same thing
disagree, the fix is to delete one of the sources, not to synchronise them.

### External devices, reordered around what depends on what

**Requested 2026-08-05.** The page now reads General → which pads count → how each enabled pad is
wired:

1. **General** keeps only the clip-on screen inset. It is a property of the phone and the pad
   together, true whether or not any device is switched on, so it leads.
2. **The enabled-device switches lost their heading.** A name and a switch say what they are, and
   the title was only pushing the pads themselves further down a page that is already short with a
   clip-on attached.
3. **The swaps moved inside each device's card**, leading its button rows exactly as they lead the
   assignable targets in the in-game screen. That placement is what makes "switch a pad off and its
   assignments *and* swaps disappear" true without any extra condition — they are in the card that
   is no longer drawn. They remain global settings displayed in a device's card, which would read
   oddly with two pads enabled and is exactly right with one.
4. **Reset moved to the foot of the assignments** and is now "Reset to defaults", because it now
   clears the global swaps as well as the stored bindings. Leaving the swaps behind would have
   reset the rows to defaults and then immediately re-swapped two of them, which is not what those
   words promise.
5. **In-game, Reset and Copy moved to the bottom** for the same reason — under the assignments they
   act on. Reset there already drops the whole per-game config, so with inheritance in place the
   swaps at the top return to following global, matching the device-wide button exactly.

### The reset cleared the swaps and the switches did not notice

**Reported 2026-08-05: Reset to defaults moved the button assignments but left the D-pad and
shoulder switches on.** The preference *was* cleared — `resetAllBindings` removes all four keys.
What did not happen was the switch looking again.

`rememberSafePreferenceBooleanSettingState` caches its value in a `mutableStateOf` and never
listens for outside writes. Fine for a switch that only ever changes by being tapped, wrong for one
a Reset button can clear from underneath. Added `liveBooleanPreferenceState`, which registers a
`SharedPreferences` change listener — the same fix, for the same reason, as
`rememberClipOnPadInsetSetting`.

**That is the third time a stale cached preference has been mistaken for a write that did not
happen.** The rule worth remembering: if anything other than the control itself can change a
preference, the control has to observe it, not sample it once.

### The device card became the whole story of a pad

Same round of notes. The clip-on inset slider moved out of its own General card and into the
device's, above the swaps — it is a fact about *that pad*, and it is the setting that changes what
the rest of the app looks like, so it leads. The "Swaps" heading went; the scope note introduces
them and now reads "These settings apply to every game. In game settings override."

`CUSTOMIZABLE_KEYS` was reordered to follow `RemapTarget`, so the device-wide list and the in-game
list read the same way down. The visible effect is that shoulders pair by side — L1, R1, then
L2, R2 — rather than by hand, which is how they sit on the hardware.

**One consequence to keep in mind:** with the slider inside the device card, switching a pad off in
settings hides its inset control, while the inset itself keeps applying — it keys off whether a
clip-on pad is physically *attached*, not whether it is enabled. Switching the pad back on is the
way out of that, but it is a corner worth knowing about.

### The copy picker that sometimes never appeared

**Reported 2026-08-05 as "this button takes a long time to load / sometimes doesn't load", and it
was a bug I had introduced two rounds earlier.** `CopyFromDialog` was composed inside the header
`item {}` of the controls list. Moving Reset and Copy to the foot of that list meant the header was
scrolled off — and therefore **disposed** — by the time the button was reachable, so setting
`showCopyPicker` had nothing composed to react to it. Intermittent because it depended entirely on
whether the header happened to still be within the LazyColumn's retained window.

Now composed as a sibling of the list, where nothing can recycle it. The listing walks the configs
tree, so it also moved off the main thread — that was the "takes a long time" half.

**Worth generalising: a dialog belongs outside the lazy list, always.** A `LazyColumn` item is not
a stable place to hang anything whose lifetime is longer than its own visibility.

### Smaller notes from the same round

- **Inset back to its own card at the top**, and each pad's card is now headed by its own enable
  switch, with everything below it collapsing when the switch is off. A disabled pad has nothing
  worth configuring, and leaving its rows on screen invited edits that would do nothing.
- **The probe's filled button is Close, not Share.** That screen swallows every hardware key it
  can, so Close is the only way out of it — the one control a stranger to the screen has to be able
  to find without reading the others first.
- **Tilt moved next to the controls entry** in the game menu. It is an input setting, and sitting
  under the core options had it reading as an afterthought.
- **The viewport row lost the settings cog**, which core options also used — two adjacent rows with
  one icon told you nothing about which was which. `OpenInFull`'s arrows read as "move this".
- **Rumble, device rumble and tilt sensitivity left Advanced settings** for a "Rumble and tilt"
  entry at the foot of the Input section. Advanced is where things go when nobody has decided where
  they belong; these are input settings. Built as a dialog first and changed to a page on request —
  the better shape, since a dialog has to be dismissed before anything else can be reached, which
  is wrong for settings you adjust and then judge by feel, and the tilt slider wants a full width
  to drag along rather than an alert's inset one.

### The two empty states now speak from the same place

**Reported 2026-08-05 with a matched pair of screenshots.** "Search games" was centred, which put
it squarely across the middle of the fork drawn behind the screen — the two overlapped and read as
one muddled thing, while the empty library's button sat clear at the top.

`LemuroidEmptyView` now aligns to the top, offset by `16.dp + (40.dp - 20.dp) / 2` — the list's top
padding plus half a button's height, less half a line of text, so the words line up with the
button by their middles rather than their tops. Written as that sum rather than as `24.dp` so it
still lines up if the list padding changes.

No button around it: there is nothing to press there, and a ring would promise otherwise.

### The empty text now matches the button it stands in for

**Reported 2026-08-05 on an annotated screenshot, a round after the alignment above.** Position was
right; everything else about the words was not. They were the theme's default body text — a size
and a colour the button beside them never used — and on the dark theme that default went pale over
amber while the button's own label stayed dark.

`LemuroidEmptyView` now takes both from the button: `labelLarge`, and `IconScreen.onScreenColour()`,
which is a fixed near-black in both themes because both backgrounds are amber. The offset arithmetic
moved with it — `labelLarge` has a 20dp line, not the 24dp assumed a round earlier, so the constant
is now `16.dp + (40.dp - 20.dp) / 2` and the two line up exactly rather than nearly.

Lesson, small but repeated: "match that" means match the *style*, not eyeball the result. Copying a
position while leaving the type and the colour to the theme is how something ends up right in one
theme and wrong in the other.

### Sentence case, everywhere

**Reported 2026-08-05.** The app mixed Title Case and sentence case at random — "Manual Sync" next
to "Cloud saves", "Select ROM Directory" next to "Select ROMs directory". Upstream Lemuroid was
inconsistent about it and every string added since had guessed.

Swept all four English `values/strings.xml` files (app, free ext, touchinput, shared) to sentence
case: first word capitalised, everything after it lower unless it is an acronym (ROM, BIOS, HD, LCD,
CRT, JIT, DS) or a proper noun (OneDrive, melonDS, RetroFork, DualShock, RetroPad, Pak). Mid-sentence
offenders went too — "Back up and Sync your saves", "This Core is not supported", "Check that All
Files access is granted".

No hardcoded UI strings exist in Kotlin to sweep — checked; the only string literal in a `Text` is a
clipboard label. Translations were left alone: they are other languages' conventions, not this one's.

### The selected tab stopped changing colour

**Reported 2026-08-05.** The bottom bar's selected item took `primary` for its glyph, so selection
changed two things at once — the well behind the icon *and* the icon's hue. Against amber the tinted
glyph read as a different control rather than the same one, lit.

Both `selectedIconColor` and `unselectedIconColor` are now `onSurfaceVariant`. The only thing
selection changes is the glyph's fill — outline to solid — which is the distinction the icons were
drawn to carry in the first place.

### Settings became the same screen as the library

**Reported 2026-08-05 with an annotated screenshot marking the card border and the title
separately.** Settings was still a stock Material page: theme `surface` behind it, and each group's
heading inside the card it headed. The library is amber with its shelf titles floating above the
cards. Two pages, two languages.

`LemuroidSettingsPage` now paints `IconScreen.brush()` — on the `Box`, not the scrolling `Column`,
because a short page would otherwise paint only as far as its content reached and leave the theme's
surface showing below it. `LemuroidCardSettingsGroup` dropped its `Surface` (which was painting the
theme's colour back over the amber) and moved the title above the `OutlinedCard`, styled
`labelLarge` in `IconScreen.onScreenColour()` and flush with the card's left edge — which is 16dp
from the screen, exactly where the library's shelf headings sit.

`LemuroidSettingsGroup` and `SettingsGroupTitleSmall` were left as they were. They are used only by
the in-game core-options screen, which is a sheet over a game and not this page.

### The clip-on inset became testable without the clip-on

**Reported 2026-08-05.** The inset could only be judged while the pad was attached, which is the
one situation where the bottom of the screen is awkward to reach — you had to drag a slider under
the controller that was the reason for the slider.

Split into two numbers. The **preset** is a preference, default 300, and is what a pad is worth.
The **live** value is what is reserved at this moment; it is a plain process-global, free to be
dragged anywhere. The hardware overrules the live value at exactly two moments — a pad appears and
it becomes the preset, a pad leaves (or was never there when the process started) and it becomes
zero. Between those, the slider owns it, and where it is let go is written back as the preset.

Two things this got right by construction:

- **Only transitions move it.** The first version keyed a `LaunchedEffect` on attachment, which
  re-fires whenever the composable is disposed and recreated — navigating between screens would
  have silently reset whatever was being tested. The arbiter compares against its own last-known
  attachment instead, so unrelated device events and recompositions do nothing.
- **A global, not a preference.** A preference would be visible to the game process too, and the
  two processes disagree about the hardware whenever one is backgrounded — they would have taken
  turns resetting each other. Each process resolving its own from the pad it can see is simpler
  and right: in-game with a pad attached it still resolves to the preset, which is the only case
  that matters there.

**Zero is not a preference.** Clarified 2026-08-06: the remembered number is the last *non-zero*
value the slider was left at. Dragging all the way down is how you look at the full screen — it is
not a claim that the pad covers nothing — so a zero moves the live value and is then forgotten.
Without that, testing against the bottom of the range would erase the number being tested, and
clipping the pad on afterwards would reserve nothing.

The ceiling is now half the screen, to the nearest 10dp, rather than a hardcoded 320 — reserving
more than half would leave the picture smaller than the pad hiding it. Computed from the screen's
*long* edge so it does not halve itself when settings is read in landscape, where the inset does
not apply anyway.

### Portrait is locked while the pad is clipped on

**Asked 2026-08-05: can the app be stopped from rotating when a controller is connected?** It
could, and it should. Nothing in the manifest declares `screenOrientation`, so every activity was
following auto-rotate — including with a controller gripping what is the bottom edge in portrait.
Tip the phone and the pad ends up along a side, held sideways, thumbsticks facing the wrong way.
There is no landscape posture for a clip-on pad, so auto-rotate could only ever get it wrong.

`ClipOnPadPortraitLock` sets `requestedOrientation` to `SCREEN_ORIENTATION_PORTRAIT` while a
clip-on pad is attached and back to `SCREEN_ORIENTATION_UNSPECIFIED` when it comes off, so the lock
is exactly as temporary as the pad. `PORTRAIT` rather than `USER_PORTRAIT`: reverse portrait would
put the pad at the top of the screen, which is no more usable than sideways.

Scoped to *clip-on* pads, not to gamepads generally — matching `ClipOnPads`, the same vendor and
product test the inset uses. A controller held separately has no opinion about which way the phone
is, and landscape is often the better way to play with one; taking that away would be a loss.

It hangs off `AppTheme`, which every mobile activity wraps in, so the library, the game, the menu
and the dialogs all obey it without each activity remembering to. `findActivity` in `LemuroidTheme`
went from private to internal to be reachable — it was already the app's one context-to-activity
walk, and a second copy of it would have been the beginning of a drift.

### The inset went shrunk and stayed shrunk

**Reported 2026-08-06 on build 131.** Starting with no pad gave a full screen, clipping the pad on
shrank it correctly — and unclipping did nothing. Only restarting the app restored the full screen,
which proves the enumeration is right at startup and that the *detach* path specifically was not
landing.

The design was the fault, not any one line of it. The previous version **wrote** the inset on each
attach and detach and kept a `lastAttached` flag to tell transitions from noise. That is
accumulated state: any event that is missed, arrives out of order, or lands while the composition
holding the listener is being torn down leaves a number that nothing will ever correct. It had
exactly one recovery path — restart the process — which is what was observed.

Rewritten as pure derivation. What is reserved is now a function, recomputed on every read, of two
pieces of snapshot state: whether a pad is attached, and what the slider was last dragged to
together with the attachment it was dragged under. The override stops counting the instant the
hardware disagrees with it, so falling back to zero needs **no event at all** — only a read. There
is nothing left to strand.

Detection got a wider net at the same time, since being wrong about the hardware is what strands
the app at the wrong size: refresh on every input-device event, on `ON_RESUME`, and once when the
watcher registers. The last two matter because a pad can be unclipped while the app is in the
background, where there may be no composition left holding a listener at all.

**Lesson, and it is the same one as the three stale-preference bugs before it:** a value that is
*written* on an event can be stranded by a missed event; a value that is *derived* cannot. Prefer
deriving. Keep written state only for what genuinely has no source to derive from.

### Opening the app when the pad clips on

**Asked 2026-08-06: can the app launch itself when the controller connects?** It can be offered,
not taken. Since Android 10 an app cannot start an activity from the background, and a broadcast
receiver *is* the background. The documented exemption is the "Display over other apps" grant —
asked for once, it applies forever and to everything, which is a lot to hand over to save a tap.
Put to the human as a choice; they picked the notification.

`ClipOnPadConnectReceiver` is a manifest-declared receiver on `ACL_CONNECTED`. Manifest-declared
rather than an `InputManager` listener because the whole point is to work when the app is *not*
running: a listener needs a live process to hold it, and a receiver is what the system will start a
process for. It posts a high-importance notification that opens the library on tap.

Its own notification channel. The app's default one is `IMPORTANCE_MIN` — correct for a background
sync, useless for something whose entire value is appearing in front of whatever is on screen at
the moment the pad clips on. A separate channel can also be silenced on its own.

**Two ways to recognise the pad, because at that instant either can be the only one available.**
`ACL_CONNECTED` arrives before the HID device has finished registering, so there may be no
`InputDevice` to read a vendor and product from; the Bluetooth advertised name is there instead,
but reading it needs the `BLUETOOTH_CONNECT` grant. Whichever answers first is enough.
`ClipOnPads` therefore carries a second key — a name prefix, "GameSir-Pocket" — against its own
documented advice about single keys. Justified because a Bluetooth name identifies the *model*,
which is the property vendor-and-product was chosen for; it is the same question asked of the only
evidence available at that moment, not a second opinion about it.

`BLUETOOTH_CONNECT` is requested when the switch is turned on, not at startup — nothing else in the
app wants Bluetooth, so asking earlier would be asking for no reason. A refusal turns the switch
back off: a setting that is on and does nothing is worse than one that is off.

**Making it bigger, 2026-08-06.** Asked whether the banner could be larger. Three levers, none of
them a custom layout: an action row, an app-icon block down the right, and a `BigTextStyle` body for
when it is pulled open. The system caps a collapsed notification's height, so that is as large as
one gets — the only thing beyond it is a full-screen intent, which takes over the screen *only while
the phone is locked* and needs its own special-access grant to do even that.

The large icon has to be rasterised rather than decoded: from API 26 the launcher icon resolves to
the adaptive XML in `mipmap-anydpi-v26`, and `BitmapFactory.decodeResource` returns null for
anything it has to inflate. Drawing the drawable into a bitmap handles both kinds, so there is no
version branch to get wrong.

**And the collapsed row cannot grow, 2026-08-06.** Reported as "no difference"; the screenshot
showed otherwise — the large icon was on the right and the expand chevron beside it, both new. What
was being looked at was the *collapsed* row, whose height the system fixes. No notification content
can change that. The action row and the longer body are real, they are just behind the chevron.

`setFullScreenIntent` was tried and **removed the same day**, unbuilt, at the human's call: it takes
over the screen only while the phone is *locked*, and the system demotes it to the same banner once
the phone is in use. A feature that works in one state and silently does nothing in the other is
worse than not having it — it teaches you to expect something that usually will not happen, and it
costs a special-access grant to be unreliable. Removed rather than shipped-and-explained.

That leaves the collapsed row as the ceiling for anything notification-shaped. The only remaining
way to open the app without a tap, locked or not, is the `SYSTEM_ALERT_WINDOW` grant, which was
declined when the feature was first scoped. Still declined; noted here so the option is not
rediscovered as if it were new.

Lesson worth keeping: "I see no difference" is a report about perception, not about the code. The
screenshot settled in one look what a second round of restyling would have chased in the wrong
direction — the change had shipped and was visible; the wrong part of it was being looked at.

**Two limits worth knowing.** The switch lives under the pad's own enable toggle, as asked, which
means it is only reachable while that pad is connected and enabled — turning the feature off later
requires reconnecting the pad. And the foreground check only sees the main process, so connecting a
pad *during* a game (which runs in `:game`) would still post. Both are accepted rather than
overlooked; say so if either bites.

### The fork stands behind settings too

**Asked 2026-08-06, after settings took the library's amber.** The colour matched but the mark did
not, so the two pages were the same shade of somewhere-different. `LemuroidSettingsPage` now calls
`ForkMark` centred in the Box that already paints the brush, declared before the scrolling column
so the cards pass over it — the same three lines the library and search each use, with no
parameters overridden, so placement, colour, width fraction and alpha are the same by construction
rather than by matching numbers twice.

That the settings cards are opaque where the library's rows were made transparent is deliberate and
unchanged: a settings row needs a surface to be legible against, and the mark reads in the gaps and
below the last card, which is where the library's shows too once its shelves run out.

## The README became a description of the app (2026-08-08)

**Asked for as a detailed assessment of the app's state, then a rewrite.** The old page was fifteen
lines of RetroFork preamble over a verbatim copy of Lemuroid's own README. It was written when this
was a plan rather than a working app and never revised, so it compressed four subsystems into one
sentence and then handed the rest of the page to someone else's project — including Lemuroid's
store badges, Lemuroid's screenshots, and a supported-systems list still advertising **DeSmuME**, a
core this fork removed on 2026-08-05. That last one is the useful detail: an appended upstream
README is not static content, it is a claim that goes stale silently.

Replaced in full. Lemuroid's copy is dropped in favour of an attribution section that links it
properly, which is what GPL-3.0 and ordinary courtesy actually ask for. `COPYING` untouched.

**What the old page never said**, and what the new one leads with:

1. **It was built entirely from a phone, by prompt**, because the app could not be downloaded. The
   constraint table is the point — no adb → on-device diagnostics; no local SDK → pure-Kotlin logic
   extracted so it unit-tests on the JVM; ephemeral sessions → state in the repo.
2. **The hardware drove the software.** No analog sticks, triggers reported as axes, and plastic
   over the lower third of the screen — each produced a real feature rather than a workaround.
3. **Configuration is files, not app state.**

Known gaps are stated rather than omitted: partial controller navigation (B2a), triggers unusable
as the *source* of a binding, and the CI smoke test that does not work.

### No jargon left undefined

**The human asked, mid-review, "what is upstream?"** — and that was the most useful question of the
session. The draft used the word **seventeen times without ever defining it.** It is fork
vocabulary, obvious inside `PLAN.md` and this file, and opaque to exactly the reader a README is
for. Every instance now names Lemuroid directly, which also keeps the credit visible rather than
abstracted behind a git term.

The same test caught two more: "the free flavour" and "the Play flavour" were used as though build
flavours were common knowledge, and the viewport section leaned on "the normalised viewport rect
that upstream already drives". Both now introduce themselves.

**Rule worth keeping for any user-facing writing here:** a word that is transparent from inside the
project is the one most likely to be invisible when it goes missing. `grep -c` the suspect term
before shipping the page.

### Ordering

The viewport section leads "What the fork adds", moved there on request. It reads better than
expected: the intro promises a picture that clears the gamepad and the hardware section explains
why that is hard, so answering it fourth — behind sync and storage — buried the payoff. It gained a
one-line opener, since leading a section is a different job from sitting inside one.

### Still missing: screenshots

The page wants two or three — the amber library, the in-game controls screen, and the phone with
the Taco clipped on. A cloud session cannot take them. Deliberately **not** added as placeholder
links, since an image link that resolves to nothing is worse than no image. Capture them into
`docs/` and they can be placed.

### Housekeeping done at the same time

`Last updated` at the top of this file said **2026-08-02**, six days stale, and **Current phase**
still read "Phase 2 and 3 done, next Phase 4, gates 0 through 7" — written before Phase 4 shipped
and Gate 8 passed. The one block the session protocol tells you to read *first* was the one most
out of date. Both corrected, and a note added that sections below are appended per topic rather
than in date order, so the summary block is the tie-break.

## Pre-public redaction pass (2026-08-08)

**Prompted by "can you review for anything sensitive before I make this public?"** The audit covered
tracked files, full git history, CI workflows and the JSON captures. Most of it came back clean and
that is worth recording so it is not re-audited: no client ID, keystore, password or token anywhere
in the repo or its history; `bootstrap-keystore.yml` masks correctly and its artifact was both
deleted *and* uploaded with `retention-days: 1`; no email addresses; Actions secrets stay encrypted
when a repo flips to public.

Three things were removed.

**1. The probe captures no longer enumerate the phone.** `docs/taco-buttons.json` and
`docs/taco-buttons-swapped.json` each listed **ten** input devices, of which nine were the phone's
own internal hardware — `sec_touchscreen`, `sec_e-pen`, `gpio-keys`, `pmic_pwrkey`, and so on, each
with a stable descriptor hash. Only the `GameSir-Pocket 1` entry is what the capture is evidence
*of*; the rest was a hardware fingerprint that happened to be in the same file. All key and axis
records are untouched — 11 presses and 8 excursions, exactly as captured.

The `device` field is `redacted` too, on request — the key is kept rather than dropped so the file
still matches what `ProbeCapture` writes, and so it reads as deliberately removed rather than never
captured. `androidRelease` stays, since the OS version is what any of these findings could actually
depend on; the model was not load-bearing for a single one of them.

**2. The MSAL signature hash is no longer published.** Removed from this file, from the `latest`
release notes and from the job summary. See the Gate 1 section for the full reasoning, including
why the copy in `lemuroid-app-ext-free/build.gradle.kts` has to stay and what the actual fix is.

**3. Commercial game titles are gone from this file.** Fourteen references across the Gate 5 sync
logs, the Gate 7 remap findings and the config-naming notes. They are replaced by genre placeholders
— `Platformer.smc`, `Racer.n64`, `Rail shooter.n64` — chosen so that every argument still works: the
racer's D-pad already steers and the rail shooter's does not, which is the whole reason two N64
games were needed to tell a working `dpadDrivesLeftStick` from a broken one.

**Still present in test fixtures**, and left alone pending a decision: `RemapStoreTest`,
`GameRemapConfigTest`, `GraphClientTest` and two KDoc comments use real titles as example
filenames. They are invented paths demonstrating a collision rule rather than a record of anything
played, which is a real distinction — but it is the user's call, not one to make silently.

### `fastlane/` deleted

Store metadata, ~1.1 MB, inherited wholesale from Lemuroid and never touched: a description opening
*"Lemuroid is an open-source emulator based on Libretro"*, Lemuroid's systems and features lists,
three Lemuroid screenshots and a TV banner.

`fastlane/metadata/android/<locale>/` is a delivery convention — **F-Droid reads that exact layout
out of a repo** to build a listing page, which is why upstream carries it. RetroFork is not
distributed and not on any store, nothing in the repo references the directory, and no workflow,
Gradle file or `crowdin.yml` touches it. So it was a megabyte of another project's store copy
asserting that this app is Lemuroid — the same staleness the appended README had, in a directory
nobody opens.

Deleted rather than rewritten. Rewriting it would mean composing store copy for a store this app
will never appear on.

### Two things deliberately NOT done

Recorded so they are not raised again as if new.

**The signature hash stays in `build.gradle.kts`.** Moving it to an Actions secret was proposed and
**rejected on 2026-08-08**, correcting an earlier note in this file that called it "the real fix".
It is not:

- The value is public by construction. `apksigner verify --print-certs` recovers it from any shipped
  APK in seconds, and the `latest` release APKs are public the moment the repo is.
- It feeds `manifestPlaceholders["oneDriveSignatureHash"]`, so a blank value yields a malformed
  `msauth://` intent filter — an app that builds, installs, and then silently cannot sign in. The
  fallback is what guarantees any clone produces a working build.
- PKCE is the actual defence against redirect hijacking and is already implemented. Hiding the hash
  does not move that.

The trade was a new silent-failure mode in exchange for concealing a value anyone can recompute. If
it is ever revisited, the only sane shape is secret **plus** a release build that fails loudly when
it is missing.

**"The human" stays.** 38 occurrences across `PLAN.md` and this file, left as they are by choice.

### Prose stopped triggering fifteen-minute builds

**Noticed by the human, 2026-08-08: "interesting to see the GitHub Actions lint and rebuild the APKs
even for a README update?"** Correct, and it had been true since Phase 0 — `build.yml` had no path
filter, so every push ran checkout-with-submodules, unit tests, ktlint and `assembleFreeDynamic`
(debug *and* R8 release, ~14 min). Of the ten commits before this one, **seven touched no code at
all.**

Runner time was the smaller half. `RETROFORK_BUILD_NUMBER` is `github.run_number`, so **a docs push
bumped the version on the Home screen for an app whose code had not changed** — directly against
this file's own standing advice to check the on-screen build number against the latest run before
reporting a bug. The number was drifting away from the thing it is supposed to identify.

Fixed with `paths-ignore` on `**/*.md`, `docs/**`, `COPYING`, `.gitignore`, `.editorconfig` and
`crowdin.yml`. `paths-ignore` skips only when *every* changed file matches, so a commit touching
both a doc and a source file still builds — which is the common shape here, since a code change and
its status.md entry usually land together. `workflow_dispatch` still forces a build on demand.

`smoke.yml` and `bootstrap-keystore.yml` needed nothing; both are dispatch-only.

### The default branch is `main` — done 2026-08-08

`PLAN.md` always said to work on `main`; the cloud-session harness pinned pushes to
`claude/plan-status-setup-4zwven`, which this file recorded as the plan's only deviation. Renamed
now that the harness no longer requires it, and before the repo goes public — renaming a *public*
repo's default branch breaks everyone's existing clones, so the order mattered.

It was the no-op this file predicted: `main` was already in `build.yml`'s trigger list, so nothing
had to change for CI to keep working, and the stale trigger entry came out afterwards rather than
before. Open PRs were retargeted by GitHub automatically.

### What history means for all of this

Worth writing down because it was asked directly. **Making the repo public exposes every commit on
every branch**, plus Actions logs, releases and unexpired artifacts. A file deleted today stays
readable at every commit that contained it. So these edits are forward-looking hygiene, not
retraction — the old blobs remain in history, and only `git filter-repo` or a fresh repo would
change that.

A fresh repo was considered and **rejected**: this history carries Lemuroid's, including 654 commits
by Filippo Scognamiglio and nine other contributors. For a GPL-3.0 fork that authorship record is
the thing the licence is built around, and squashing it away to hide a phone model would be a bad
trade. The principle, if it ever comes up again: **clean before publishing, never after** — once
public, orphaned commits stay reachable by SHA and anyone may already have cloned.

## Backlog — raised by the human, not yet scheduled

Neither blocks a phase. Both come from real use of the Pocket Taco.

### B1. Home button outside a game closes the app

**Reported 2026-08-02, build 50.** In game, Home opens and closes the menu correctly — the
Gate 6 fix works. Outside a game it still tears the app down, because only `GameViewModelInput`
and `GameMenuActivity` handle `KEYCODE_BUTTON_MODE`; nothing in the library UI does, so it
reaches the framework.

**Wanted:** Home opens Settings from the library instead.

Implementation note: `MainActivity` needs the same `dispatchKeyEvent` treatment as
`GameMenuActivity` — consume `BUTTON_MODE` on `ACTION_DOWN`, navigate to
`MainRoute.SETTINGS`, and swallow the release. Consider making it a toggle for symmetry with the
in-game behaviour: pressing it again from Settings goes back.

### B2. Make the whole app navigable by the Pocket Taco

**Reported 2026-08-02, clarified by the human: the goal is that when the Taco is connected, the
entire app can be driven from the pad — not just gameplay.** Today the pad only works inside a
game; the library, settings and dialogs are touch-only.

Two separable problems, both needed:

**B2a — controller navigation.** Focus traversal, activation, and back, across every screen.

> **RESOLVED 2026-08-03 — the framework does the conversion.** Probe run with motion pass-through
> on recorded **both** `AXIS_HAT_X/Y` rows **and** `KEYCODE_DPAD_*` rows. So
> `ViewRootImpl.SyntheticJoystickHandler` fires for this pad, and B2a does **not** need to
> synthesise D-pad keys itself.
>
> That removes the largest unknown. D-pad focus traversal should work once there are focusable
> targets to traverse. Note the synthesis only happens for motion the app leaves *unhandled* —
> so any screen that consumes generic motion events will kill it, which is a constraint on how
> the game screen and any future overlay behave, not on the library UI.

Also needed regardless:
- **Activation.** Compose treats Enter / `DPAD_CENTER` as a click. The Taco sends
  `KEYCODE_BUTTON_A` (96), which is not one of those, so A must be mapped explicitly.
- **Back.** `KEYCODE_BUTTON_B` conventionally; the framework does not do this for us either.
- **Visible focus.** The mobile Compose UI has no focus indicators at all — it was designed for
  touch. Every navigable surface needs a focus visual, or the pad moves an invisible cursor.
- **Initial focus** per screen, or the first D-pad press does nothing.
- Upstream's **leanback/TV variant is already controller-navigable** and is worth reading as a
  reference, but it is a separate UI tree — not reusable directly.

**B2b — the physical occlusion.** The pad covers the bottom of the screen, so content needs
shifting up app-wide, not only in gameplay. This widens PLAN.md Phase 4, which scopes the
repositionable viewport to gameplay only. Both are "reserve N pixels at the bottom" — one for the
emulator surface, one for the whole app — so design them together rather than retrofitting.

- Detect connection via `InputDeviceManager.getGamePadsObservable()`, which already exists and is
  reactive, rather than a manual setting.
- The offset is device-specific: store it adjustable, not as a constant.
- Likely split: a global preference for the app UI, `remap.json`'s `viewport` block for per-game
  gameplay. The library is not per-game, so one value cannot serve both.

Sequencing note: B2a is the larger piece and the one that makes the pad genuinely useful away
from a game. B2b is cosmetic until B2a exists — you cannot appreciate an unobstructed library you
still have to reach past the pad to touch.

**Revised estimate after the 2026-08-03 probe result:** with D-pad synthesis confirmed working,
B2a reduces to four things, none of them speculative — focus targets on every navigable surface,
focus visuals (the mobile UI has none, it was built for touch), `BUTTON_A` mapped to activation
(Compose only treats Enter and `DPAD_CENTER` as a click), and `BUTTON_B` mapped to back. B1 is the
first slice of the same work.

## Family style (2026-12-27)

The banner, Settings, questions and messages now follow the style guide of the owner's other apps.
What is easy to undo by accident:

- **The banner is at the top and there is no bottom bar.** The controller-face bar went because it
  took 80dp out of what a clip-on pad leaves of the screen. The banner's sizes and the three line
  icons are shared with the other apps. Tapping the icon, name or version opens the `latest` release
  in the browser, to compare its build number with the version (2026-12-31).
- **Changed wording has a new string key**, so no locale shows a translation of the old text. The
  new strings exist in English only.
- **`displayToast` shows an in-app message** on a screen that has an `AppMessageHost`, and a toast
  elsewhere. In a game the host exists only while a pad is attached, so it never sits on the touch
  controls.
- **A cloud session can build and draw the screens** when its network allows `dl.google.com` and
  `jitpack.io`: install platform 35, then `./gradlew :lemuroid-app:testFreeDynamicDebugUnitTest`.
  Maven Central may answer 429; Google's mirror of it works.
- `ScreenPicturesTest` draws the main screens to `lemuroid-app/build/pictures`, and
  `.github/workflows/pull-request.yml` compiles, tests and lints a pull request without publishing.

## GitHub sync (2026-12-28)

In-game saves (`saves/`) and button layouts (`configs/`) sync through a private GitHub repo, with
every earlier save kept and restorable in the app. Manual states (`states/`, slots 1 to 4) go there
too, only the latest of each. The owner's decisions: OneDrive stays beside it until GitHub has
proved itself, then goes; one of the two is in use at a time; the four slots are history enough for
states; the automatic state is never synced. Build 149 works on the owner's phone against the real
GitHub, with saves arriving within half a minute. **Builds 148 and 149 kept states with history on
the main branch; the branch without history has not been tried there yet.**

- **Code:** `lib/savesync/github/` in `retrograde-app-shared`. `GitHubSyncEngine` decides,
  `GitHubClient` talks to the API, `GitHubSaveSync` is what the app calls. The tests run it against
  `PretendGitHub`, which uses real git hashes.
- **Compared by content, not by time.** Each file is compared with what it was when the two sides
  last agreed (`SyncBase`). OneDrive's rule, newest time wins, lets a game exit renew an old save.
- **Both changed:** the later save is used, and the other goes into the history first.
- **Nothing goes missing by itself.** A file missing on one side is copied back. The one thing
  deleted everywhere is a state slot someone deleted in Save history: the states' commit says so
  in a line of its own, and a device deletes its copy unless the slot was saved again there. That
  line stays until the slot is used again.
- **The commit message carries each file's time and device**, one line per file. The Save history
  page reads it, so changing the format breaks old entries.
- **Deleting in Save history hides, it does not erase.** Git can't drop one old commit without
  rewriting everything after it, so `deleted-saves.txt` lists the copies no longer shown, for every
  device. The newest copy can't be deleted: it is what the devices sync.
- **A save that arrives sets the automatic state aside** (`.state.aside`). Otherwise the game would
  start from that state and the save would seem not to have come.
- **A sync starts each time a game is left.** Quitting reaches `GameLaunchTaskHandler`; leaving by
  the Home button writes the save in the game's own process, which tells the main one through
  `GameSavedReceiver`. Build 147 missed the second, and left the first to work that Android may
  hold back for hours. While a game is open a sync only sends: the game would write over anything
  received when it closes.
- **States have a branch of their own**, named after the saves' one with `-states` added. It is one
  commit without a parent, replaced at each sync, so it never grows; GitHub clears what fell off in
  its own time. That one commit lists the date of every file. The replacing is forced, which GitHub
  can't do conditionally, so the branch is looked at just before; `replaceBranch` refuses any other.
- **A state is three files:** the state, its `.metadata`, and a picture under `previews/<core>/`.
  `SlotFiles` keeps them in one commit. The picture's folder is the app's private one on the
  device. A state over 30 MB is left out, and only the log says so.
- **Playing from Save history.** A slot's index travels in the game's intent, and the loader reads
  that slot where it would have read the automatic state. An in-game save starts as Restart does. If
  Android closes a game in the background and brings it back, it goes on from its automatic state
  instead, whatever it was started from. Works on the owner's phone (build 151).
- **Search is in the library**, at the right end of the first heading, and the Search page and its
  banner button are gone (owner's choice). It filters titles in memory, so part of a word is enough;
  the database search it replaced is only used by the TV interface. The first shelf and the first line
  of results share one list item, or typing would take the field away.
- **With a clip-on pad attached, the search has a keyboard of its own** (`PadKeyboard`), just above the
  pad. Android's sits behind it and an app can't move that one. The D-pad moves the highlight, A types, X
  deletes, B closes the search (owner's choice), and Done leaves the results. It is one focusable with
  its own highlight, because a button can't hold the focus in touch mode. Without a pad, and in the
  GitHub fields, where a token is pasted, Android's keyboard is used. Not tried on a phone yet.
- **A page scrolls 64dp past the button that has the focus** (`FocusMargin`). With a pad attached the
  D-pad does the scrolling, and Compose stops at the button's own edge, which cut off the last save.
- **A pad's B is Android's Back, except that it never leaves the app** (`goBackInsideTheApp`).
  `MainActivity` takes B before any screen sees the key, so a screen that wants it needs a
  `BackHandler`, not a key handler; build 154's search had the second, and B did not close it. Until
  then B also popped the library itself, which emptied the navigation. The pad's Home opens Settings
  and closes it again.
- **The game the controller is on grows** (`LemuroidGameCard`), with no outline (owner's choice), over
  what is around it. The box with the focus keeps its size and the card inside it grows, because
  scrolling to a box that is growing stops short. Every place for a card has to leave it 9dp at the
  sides and 12dp above and below; a shelf's margin is inside the row for that reason. Works on the
  owner's phone (build 156).
- **Left and Right stop at the ends of a row of games** (`staysInRow`). Compose otherwise goes on to the
  nearest thing further that way anywhere on the screen, which was a button in the banner.
- **The badge on a cover** tells what is on this device (`SaveMarksReader`), looked at when the library
  opens, comes back, or a sync ends. Many games write a save file when first started, before anyone
  saves, so the disk means "has a save file", not "has progress". Only a file of one repeated byte is
  known to be blank.
- **Replacing a file on the owner's phone left its old time on it** (seen in the repo, build 148:
  two different saves of one slot, both dated 08:30:30). Saves are now dated outright when written,
  and a sync does not believe a changed file that claims to be no newer than the last one.
- **The token is not a preference.** `TokenStore` keeps it encrypted, outside Android's backup. It
  must never reach a log, an export or an address. A public repo is refused at every sync.
- **Until someone chooses, a OneDrive that was set up goes on as before** (`GitHubSaveSync.choice`).
- To remove OneDrive later: the `ACCOUNT` choice, `AccountSyncContent`, and `savesync/` in
  `lemuroid-app-ext-free`.

## README pictures (2026-12-29)

The README's pictures are in `docs/screenshots/`, drawn from the real screens by a copy of
`ScreenPicturesTest` with made-up games, at 384 by 832 dp. The controller under them and the game
scenes are drawings. They replaced seven uploads from August that showed the old look. The script is
not in the repo, because its output is only wanted when a screen in the README changes.

## Open questions

- ~~**Smoke test:** which option?~~ **Settled 2026-08-02: option 1, accept it.** The KVM
  hypothesis behind the blockage turned out to be measurably false, but the real cause is
  undiagnosed and nothing depends on it. See the BLOCKED section.
- **Chunked upload** (>4 MB) has never run against real Graph — see the states-sync section.
  Not blocking; revisit when a PSP-class system is added.
- Nothing else blocking. Gate 6 is passed; Phase 3b/3c is in progress.
