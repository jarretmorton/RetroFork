# RetroFork — Session Status

> Living state file. Read this and `PLAN.md` at the start of every session.
> Update and commit before every session ends.

**Last updated:** 2026-08-01 (session 1)

---

## Current phase

**Phase 2 — OneDrive sync — DONE**, fully verified on device at Gate 5 (saves, states and
configs all converge against real Graph).
**Phase 3a — controller probe — DONE**, Gate 6 run captured. The capture was taken with two
non-default GameSir app toggles set, so a native-defaults re-run is pending before 3b/3c is
built on it — see "Gate 6 outcome" and "Vendor-app toggles".
Phases 0 and 1 are done (Phase 0 minus the emulator smoke test, see the BLOCKED section).
Gates 0, 1, 2, 3, 4, 5 and 6 all passed.

## Gate 6 outcome (2026-08-01, build 0.33) — PASS, with a correction

> **Read this first.** The capture below was taken with two non-default toggles set in the
> GameSir app's Button Settings: **Swap D-Pad with Left Joystick = ON** and **Swap L1 and L2 =
> ON**. That was not known when the findings were written, and it invalidates finding 2 and
> muddies finding 3. The file is kept as `docs/taco-buttons-swapped.json` because it is a useful
> record of what those toggles do. A native-defaults re-run is pending; see "Vendor-app toggles"
> below.
>
> Findings 1 and 4 are unaffected — no toggle touches device enumeration or Menu/Home.

Four findings, two of which change the plan.

### 1. One InputDevice, not several

`GameSir-Pocket 1`, descriptor `6d1abd6f295aa0f51168ff5c50da54a50563eaca`, vendor `13623`
(0x3537), product `4402`, sources `gamepad|joystick|keyboard`. Every key and axis in the run came
from that single descriptor. **The resolver does not need to merge across descriptors** — the
other nine devices in the capture are the phone's own (touchscreen, e-pen, power key, and so on).
Keep keying config off `descriptor`: it is stable across reconnects in a way `deviceId` is not.

### 2. The D-pad reported as the left stick — CAUSE FOUND: a vendor toggle, not the hardware

Presses produced `AXIS_X` / `AXIS_Y` at exactly ±1.0. **No `AXIS_HAT_X/Y` rows and no
`KEYCODE_DPAD_*`**, even though the device advertises both HAT axes.

**This was `Swap D-Pad with Left Joystick = ON` in the GameSir app**, not the pad's native
wiring. The analysis below is still correct about what *happens* in that configuration — and the
N64 prediction still stands while the toggle is on — but the fix is a toggle, not the
`DPAD_FROM_LEFT_STICK` synthesis proposed at the end. Do not build that synthesis until the
native-defaults capture says it is needed.

`GameViewModelInput` branches on `ControllerConfig.mergeDPADAndLeftStickEvents`:

- **merge = true** (21 configs: NES, SNES, GB, GBA, Genesis, PSX_STANDARD, MAME, …) —
  `sendMergedMotionEvents` takes `max(|HAT|, |X|)` and sends it to *both* `MOTION_SOURCE_DPAD`
  and `MOTION_SOURCE_ANALOG_LEFT`. The Taco's D-pad works.
- **merge = false** (6 configs: **N64**, PSX_DUALSHOCK, PSP, DESMUME, DOS_AUTO, NINTENDO_3DS) —
  `sendSeparateMotionEvents` routes HAT→DPAD and X/Y→ANALOG_LEFT only. The Taco never emits HAT,
  so **its D-pad drives the analog stick and the digital D-pad reads as dead** on those systems.

With the swap on, PLAN.md 3b's premise reads backwards: the plan assumed a stick-less pad needs
*synthetic analog* targets, but in that configuration analog is what it already has and the
digital D-pad is what is missing — on exactly the systems the plan cared about.

Whether any of that survives with the toggle off is the open question. **Do not write code
against this finding yet.**

Note the toggle is also a genuine capability, not just a mistake: on a pad with no physical
stick it is the only way to get analog control for N64. The real design question for 3b/3c is
whether RetroFork should synthesise both directions itself (D-pad→stick *and* stick→D-pad,
per game) so the vendor toggle can stay at its default and every remap lives in the
`Emulation/` tree.

### 3. Triggers report three times each

> Affected by `Swap L1 and L2 = ON`: the *logical* L2 in this capture is the physical L1 button.
> The three-signals-per-trigger behaviour is real, but which physical button produces it needs
> the native re-run to confirm. This also explains an ordering anomaly in the capture —
> `BUTTON_L2` at order 8 and `BUTTON_L1` at order 11, backwards from the order pressed, which is
> exactly what the swap produces.

Left trigger emits `KEYCODE_BUTTON_L2` **and** `AXIS_LTRIGGER` **and** `AXIS_BRAKE`; the right
emits `KEYCODE_BUTTON_R2`, `AXIS_RTRIGGER`, `AXIS_GAS`. Upstream `InputClassGamePad.AXES_MAP`
already folds `AXIS_LTRIGGER`/`AXIS_BRAKE`→L2 and `AXIS_RTRIGGER`/`AXIS_THROTTLE`→R2, so the
duplication is handled — but note it maps `AXIS_THROTTLE` (19) and the Taco sends `AXIS_GAS` (22),
which is unmapped. Harmless today because `AXIS_RTRIGGER` covers it. The per-game resolver must
not bind these axes independently or one pull will fire L2 three times.

### 4. Menu and Home are the opposite of what the plan expected

Exactly one key arrived after START: `KEYCODE_BUTTON_MODE` (110), scanCode **316**. 316 is Linux
`BTN_MODE`, the standard guide/home button. Combined with the observation that Menu appeared to
do nothing while Home "registered like any other button":

- **Home → `KEYCODE_BUTTON_MODE`, fully mappable.** It is *not* `KEYCODE_HOME`, so the OS does
  not intercept it and it does not jump to the launcher. This is the natural home for
  `ACTION_OPEN_MENU`.
- **Menu → nothing capturable.** No key event, no axis. Most likely a device-local function
  (mode switch / pairing) that never reaches HID. Exclude it from the remap UI with a note.

PLAN.md predicted the reverse. No accessibility-service workaround is needed or wanted; there is
simply nothing to bind for Menu.

### Probe UI fixes from the same run

- The title rendered under the status-bar clock — Android 15+ draws activities edge-to-edge and
  the activity applied no insets. Fixed with `safeDrawingPadding()`.
- Four buttons did not fit one line, wrapping "Close" mid-word, and used three different button
  styles. Now a `FlowRow` with one filled primary and three matching outlined secondaries.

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

**Re-run the probe with the GameSir app back at defaults** — specifically `Swap D-Pad with Left
Joystick` and `Swap L1 and L2` turned **off**. Hit **Clear** first, then the same sequence:
D-pad ↑ ↓ ← →, A, B, X, Y, L1, L2, R1, R2, Select, Start, Menu, Home. Share the capture.

That gives the native baseline 3b/3c must be built against. What it settles:

- whether the D-pad natively emits `AXIS_HAT_X/Y` (expected) or something else;
- whether the pad has usable analog axes at all with the swap off — which decides whether
  RetroFork needs to synthesise a stick for N64;
- which physical shoulder button is the analog trigger.

## Gate 5 outcome (2026-08-01, build 0.23) — PASS

- OneDrive sign-in completes against real Microsoft servers. **PASS**
- `Emulation/` appears in OneDrive with the mirrored tree. **PASS**
- A new local save uploads. **PASS**
- Deleting a local `.srm` and syncing restores it. **PASS**
- **Convergence confirmed.** Two syncs three minutes apart:
  `13:36:54 snes/Super Mario World.srm -> UPLOAD_NEW` then
  `13:39:51 snes/Super Mario World.srm -> NOTHING`. The `fileSystemInfo` PATCH sticks on real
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
              n64/Mario Kart 64.n64.state               -> NOTHING
              n64/Mario Kart 64.n64.state.metadata      -> NOTHING
              snes/Super Mario World.smc.state          -> NOTHING
              snes/Super Mario World.smc.state.metadata -> NOTHING
```

`4 remote` means the uploads landed on an earlier run; the 14:13 run already showed them
converged. **This confirms the core→systemId widening** (`systemIdsForCore`): two cores selected,
files under *both* `n64/` and `snes/` passed `SyncPlanner.filterKeys`. A broken widening would
show `0 to consider` against 4 local files.

Saves converged in the same run (`2 remote, 2 local, 2 to consider`, both `NOTHING`).

Still unexercised: the **chunked upload** path (`createUploadSession` + 3.2 MiB chunks), which
only engages above 4 MB. The largest state in the test library is the N64 one at 1.2 MB, so
every real upload so far took the simple `PUT`. Covered by `GraphClientTest` against
MockWebServer, never against real Graph. It becomes reachable with a PSP/Dreamcast title, or can
be forced with a throwaway >4 MB file dropped into `Emulation/saves/`.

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
- **MSAL signature hash:** `0DWkpBbC50T6CvH970JwqVYlQpI=`

**Correction to the Gate 1 note, which matters at [GATE 4]:** only **one** hash needs
registering in Azure, not two. The debug build type uses `signingConfig = signingConfigs["release"]`,
so once the secrets existed both APKs became signed by `retrofork.jks` and share that single
hash. The debug-keystore hash printed by `bootstrap-keystore.yml` is now irrelevant — ignore it.

Every build republishes this hash in the `latest` release notes and the job summary, so Gate 4
never has to go hunting for it.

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

- Working branch: **`claude/plan-status-setup-4zwven`** (the cloud-session harness pins pushes
  to this branch; `PLAN.md` says "work on `main`" — the branch name is the only deviation).
  All workflows also trigger on `main`/`master`, so promoting later is a no-op.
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
- [x] **[HUMAN GATE 6] — PASS**, probe run captured (see "Gate 6 outcome"). Re-run pending with
      the GameSir app at defaults; findings 2 and 3 depend on it.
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

**Leading hypothesis:** this private repo's standard 2-core runners have **no `/dev/kvm`**, so
the x86_64 emulator falls back to pure software emulation and will never boot in any
reasonable time — no AVD tuning can fix that. Run #3 added a **"Check hardware acceleration"**
step that prints exactly this; its output settles the question. Expand that step on the newest
Smoke run in the Actions UI (it is two lines, easy to read on a phone).

**Options, if the KVM check confirms no acceleration:**
1. **Accept it.** Phases 1+ still self-verify through JVM unit tests, which run fine in CI.
   Crash-on-launch then gets caught by the human at each gate — one wasted 5-minute cycle,
   occasionally. This is the cheapest option and does not block anything.
2. Make the repo **public**, which gets 4-core runners with KVM (this is a GPL fork of a
   public project, so there is nothing secret in the code — but note the secrets stay secret
   either way, and a public repo means public release APKs).
3. Pay for a **larger runner** with nested virtualisation.
4. Replace the emulator check with a **Robolectric** JVM test that instantiates the main
   activity. Catches a subset of launch crashes, needs no emulator, runs in seconds.

Nothing here blocks Gate 1 or Gate 2 — the build pipeline itself is green and proven.

## Open questions

- **Smoke test:** which of the four options above (default: option 1, accept it)? Needs the
  human's call, or at least a look at the KVM check output.
- **Chunked upload** (>4 MB) has never run against real Graph — see the states-sync section.
  Not blocking; revisit when a PSP-class system is added.
- Nothing else blocking. Gate 6 is passed; Phase 3b/3c is in progress.
