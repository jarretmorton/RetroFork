# RetroFork — Phone-First Execution Plan (zero computer)

> **Premise:** The app store doesn't have the app. The closest open-source project (Lemuroid) is 90% of it. This plan turns it into the missing 10% — **using no computer at any point**. Everything happens from a phone: Claude Code cloud sessions do the engineering, GitHub Actions does the building, and the phone in your hand does the installing and testing.
>
> **For the human:** In the Claude app's Code tab, start a session connected to your `retrofork` repo and say: *"Read PLAN.md and docs/status.md, then continue."* That's the whole ritual, every session. Stop points marked **[HUMAN GATE]** tell you exactly what to do on the phone and what to paste back.

---

## Mission

Build **RetroFork**, a personal sideloaded fork of Lemuroid (https://github.com/Swordfish90/Lemuroid) with:

1. OneDrive save sync (free flavor, zero Play services)
2. Saves/states/configs in a user-visible `Emulation/` tree beside the ROMs, browsable in the Files app
3. Full GameSir Pocket Taco support: per-game remapping of every button (including Menu and Home if the hardware allows), configs stored in the same tree
4. A repositionable gameplay viewport (the Taco physically covers the lower screen)

## How phone-first changes the build (vs. a desktop machine)

- **Cloud sessions are ephemeral.** No memory between sessions → all state lives in the repo: this file at the root as `PLAN.md`, plus `docs/status.md` updated and committed before every session ends.
- **CI is the only builder.** GitHub Actions builds every push and publishes installable APKs; the human installs by tapping a link. This moves CI from "optional polish" to Phase 0 foundation.
- **No adb, ever.** On-device diagnostics (ring-buffer log, crash handler, share button) replace logcat; the controller probe writes a shareable JSON instead of relying on `adb logcat`.
- **An emulator smoke test in CI** catches crash-on-launch before a human wastes a 5-minute install cycle.
- **Slower loop, same destination.** Each device-test cycle is ~5 minutes instead of seconds — so work is batched, self-verified in CI first, and device gates are used deliberately.

## Ground rules for Claude Code

- **Session protocol:** On start, read `PLAN.md` + `docs/status.md`. Before ending or at any natural pause, update `docs/status.md` (phase, done, in-flight, next, open questions) and commit. Scope roughly one phase or sub-phase per session.
- **Autonomy contract:** Proceed without asking except at [HUMAN GATE]s. Two failed fix attempts on the same error → stop, write findings to `status.md`, report hypotheses.
- **Self-serve CI debugging:** When a workflow fails, fetch and read the Actions logs yourself (`gh run view --log` or the API — the session's GitHub credentials cover the connected repo). Never ask the human to relay CI errors.
- **Sandbox builds — try, then fall back:** Attempt to install JDK 17 + Android cmdline-tools in the session sandbox (`sdkmanager`, auto-accept licenses) so `./gradlew compileDebugKotlin` and unit tests run in-session for fast feedback. If the environment blocks it, fall back to push-and-let-CI-compile — but never push code that hasn't at least passed local compilation when the sandbox permits it.
- **Discover, don't assume:** Verify Gradle variant names, class names, and paths against checked-out source. The Appendix lists facts verified July 2026; re-confirm before relying.
- **Git discipline:** Work on `main` of the private repo. Keep an `upstream` remote (Swordfish90/Lemuroid) for future rebases. Small commits, prefix `[phase-N]`. Never commit secrets — keystore and client IDs exist only as Actions secrets and untracked files; check `git status` before every commit.
- **Scope guard:** `lemuroid-app-ext-play` is reference-only. Don't touch the `lemuroid-cores` submodule contents. No dependency upgrades beyond what phases require.

---

## [HUMAN GATE 0] — Phone & repo readiness (~10 min, browser + app)

1. On github.com in the phone browser: create a **private** repo named `retrofork` (empty, no README).
2. In the Claude app's Code tab: create a session and connect it to `retrofork` (authorize the GitHub integration for that repo when prompted).
3. On the phone: allow app installs from your browser and Files app (Settings → Install unknown apps).
4. Stay signed into github.com in the phone browser — that's how you'll download builds from the private repo.
5. Have the Pocket Taco charged (needed from Phase 3).

**Report:** "Gate 0 done" (+ your GitHub username if the repo path isn't obvious to the session).

---

## Phase 0 — Import, rebrand, CI foundation

1. **Import upstream:** `git clone --recursive https://github.com/Swordfish90/Lemuroid` (the submodule brings prebuilt emulator cores — nothing native is ever compiled here), push into the connected `retrofork` repo as `main`; add `upstream` remote. Commit `PLAN.md` (this file) and `docs/status.md`.
2. Discover exact free-flavor variant names via `./gradlew tasks` (sandbox) or a discovery CI run; record them in `status.md`.
3. **Rebrand:** applicationId → `com.jarret.retrofork`, display name → "RetroFork". Update any hardcoded package references. Leave GPL/copyright notices intact.
4. **Version stamping:** `versionName = "0.<github.run_number>"` injected by CI, and render the build number subtly on the main screen — the human must always be able to tell which build is installed.
5. **Workflows:**
   - `build.yml` — on push to `main`: assemble free **debug** and free **release** (signed from secrets, once they exist); upload artifacts; also attach the APKs to a rolling **pre-release tagged `latest`** so the phone gets a direct tap-to-install `.apk` link (artifact ZIPs are clumsy on mobile).
   - `bootstrap-keystore.yml` — manual dispatch, runs **once**: `keytool -genkeypair` (RSA 2048, 25y), then emits a single artifact containing: base64 keystore, generated passwords, alias, and the **MSAL base64 signature hash** derived from the cert. Prints instructions for Gate 1.
   - `smoke.yml` — on `phase-*` tags: boots a headless API 34 emulator, installs the debug APK, launches the main activity, fails on crash, uploads logcat as an artifact. Deliberately not on every push (slow); use it before every human gate.

### [HUMAN GATE 1] — Secrets bootstrap (~10 min, one-time)

1. Actions tab (phone browser) → run `bootstrap-keystore` → download its artifact.
2. Repo Settings → Secrets and variables → Actions: add `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` from the artifact.
3. **Save the artifact file and passwords in your password manager, permanently.** Losing this keystore means a new signature: MSAL re-registration *and* uninstall/reinstall (losing on-device data). This is the one thing in the whole project you must not lose.
4. Delete the workflow-run artifact from GitHub afterward (Actions run page → delete artifact).

**Report:** "secrets set" — Claude Code then re-runs `build.yml` and confirms a signed release APK appears on the `latest` pre-release.

### [HUMAN GATE 2] — Baseline on device

Releases page → `latest` → download the debug APK → install → point RetroFork at any ROM folder → play one game (audio, video, touch controls). **Report pass/fail.** This proves the pipeline end-to-end before any surgery.

---

## Phase 1 — User-visible storage tree + on-device diagnostics

**Target layout** (root chosen at onboarding, default `/storage/emulated/0/Emulation/`):

```
Emulation/
  roms/<system>/Game.ext
  saves/<system>/Game.srm
  states/<system>/Game.state*
  configs/<system>/Game.remap.json   ← Phases 3–4
  logs/retrofork.log                 ← diagnostics (rotating)
```

1. **Permission:** sideload-only app → use `MANAGE_EXTERNAL_STORAGE`; onboarding fires `ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION` and confirms the root. Raw `java.io.File` paths throughout; internal-storage fallback when permission is absent.
2. Rework the directories provider in `retrograde-app-shared` (`lib.storage.DirectoriesManager` as of July 2026) to resolve saves/states under the tree per system ID (reuse Lemuroid's existing system IDs so scanning and saves agree); audit every consumer, including what the game activity hands to LibretroDroid. One-shot migration from internal storage with a done-marker.
3. **Diagnostics (the adb replacement — everything later depends on it):**
   - Rotating ring-buffer file logger → `Emulation/logs/retrofork.log` (cap ~1 MB), wrapping key subsystems (storage, sync, input, viewport).
   - Uncaught-exception handler → `Emulation/logs/crash-<timestamp>.txt` with stack trace + build number.
   - Settings → **Diagnostics** screen: view tail, **Copy** and **Share** buttons. The human's bug report is: share → paste into the session.
4. Self-verify: unit tests for path resolution and log rotation; tag `phase-1` → emulator smoke green.

### [HUMAN GATE 3] — Storage on device

Install the new build (check the on-screen build number!). Grant All Files access. Play 2 min, save in-game, make a savestate, exit. In the **Files app**: confirm `Emulation/saves/<system>/` and `states/` contain files; delete the `.srm`; relaunch → game starts fresh. **Report pass/fail + paste Diagnostics output** (Claude Code sanity-reads the log lines for the session).

---

## Phase 2 — OneDrive sync

### [HUMAN GATE 4] — Azure registration (~15 min, phone browser)

Claude Code first posts: the applicationId and the **signature hash** from the bootstrap artifact (also recomputed and printed by CI for verification). Human, at portal.azure.com → Microsoft Entra ID → App registrations:

1. New registration, "RetroFork", **Personal Microsoft accounts** (add work accounts only if you'll use one).
2. Add platform → **Android** → paste package name + signature hash (the portal generates the `msauth://` redirect).
3. API permissions → Graph → Delegated → `Files.ReadWrite` (+ `offline_access` if listed).
4. **Paste back the Application (client) ID.** Claude Code stores it as an Actions secret / injected resource — never in git.

### Implementation (autonomous)

1. MSAL (`com.microsoft.identity.client:msal`), single-account; `msal_config.json` templated with the client ID at build time; `ActivateOneDriveActivity` for interactive sign-in via `getSettingsActivity()`; `acquireTokenSilent` for background syncs; `getProvider()` → "OneDrive".
2. Replace the free flavor's stub `SaveSyncManagerImpl` (`isSupported() = false`) by porting the play flavor's ~333-line implementation: keep its provider-agnostic core (timestamp differ; local-only/remote-only/both-updated handlers; file maps), swap only the I/O.
3. Graph via OkHttp (no SDK): remote root mirrors local at `/me/drive/root:/Emulation/{saves,states,configs}`; list children with `$select=name,size,lastModifiedDateTime,file` (+ paging); `GET .../content` down; `PUT .../content` under 4 MB, `createUploadSession` + chunks at/above (PSP/N64 states exceed it). **Every upload sets `fileSystemInfo.lastModifiedDateTime` to local mtime** — otherwise the differ sees phantom remote changes forever. Sync includes `configs/`. Wi-Fi-only toggle.
4. Self-verify: MockWebServer unit tests — differ decisions, both upload paths, mtime set, 401→silent-refresh retry, paging. Tag `phase-2` → smoke green.

### [HUMAN GATE 5] — Sync on device

Install; Settings → sync → sign in. (a) Sync; confirm on office.com that `Emulation/` appeared with your saves. (b) Change a save, sync, confirm the OneDrive copy's modified time matches the local file. (c) Delete a local `.srm`, sync, confirm restore. **Report + paste the Diagnostics sync lines.**

---

## Phase 3 — Pocket Taco input & per-game remapping

### 3a. Button probe (build first — everything downstream depends on its output)

Add a debug **Controller Probe** screen: full-screen key/motion listener showing, per press, an on-screen table of `deviceDescriptor`, device name, `keyCode` (name + int), `scanCode`; consuming events where possible. It writes the accumulated capture to `Emulation/configs/taco-buttons.json` and offers a **Share** button.

### [HUMAN GATE 6] — Probe run

Pair the Taco → open the probe → press exactly this sequence, ~2s apart: D-pad ↑ → ↓ ←, A, B, X, Y, L1, L2, R1, R2, Select, Start, **Menu**, **Home**. Note whether pressing **Home** does anything system-level (jumps to launcher). **Share `taco-buttons.json` into the session** + the Home observation.

Claude Code then commits the file to `docs/`, and rules on Menu/Home:
- Capturable codes (`KEYCODE_BUTTON_MODE`, `KEYCODE_MENU`, vendor scanCodes) → fully mappable.
- True `KEYCODE_HOME` (OS-intercepted) → documented as unmappable, excluded from the remap UI with a note; no accessibility-service workarounds.
- Record whether the Taco enumerates as one InputDevice or several; the resolver must merge across all its descriptors.

### 3b. Config schema v1 — `configs/<system>/<GameFileName>.remap.json`

```json
{
  "version": 1,
  "viewport": { "portrait": { "anchor": "top", "heightPct": 62, "offsetYPx": 0 },
                "landscape": null },
  "devices": {
    "<device-descriptor>": {
      "bindings": {
        "KEYCODE_BUTTON_L1": "RETRO_L",
        "KEYCODE_BUTTON_MODE": "ACTION_OPEN_MENU",
        "KEYCODE_BUTTON_Y": "ANALOG_LEFT_UP"
      },
      "analogMagnitude": 1.0
    }
  }
}
```

Targets: libretro pad IDs (`RETRO_A`…`RETRO_R2`, `RETRO_START`, `RETRO_SELECT`), synthetic analog (`ANALOG_LEFT_UP/DOWN/LEFT/RIGHT` + right-stick equivalents — the stick-less Taco needs this for N64), app actions (`ACTION_OPEN_MENU`, `ACTION_QUICK_SAVE`, `ACTION_QUICK_LOAD`, `ACTION_QUIT`).

### 3c. Wiring

1. Audit the existing input stack (`lemuroid-app` under `app/shared/input` — per-device global bindings exist upstream). Add a **per-game override resolver**: at launch, load the config, deep-merge over device defaults for the session only; unknown keys ignored with a logged warning.
2. Synthetic analog → LibretroDroid motion events with `analogMagnitude`; release returns axis to 0; simultaneous opposing presses cancel to 0.
3. In-game menu → **Controls for this game**: press-to-assign across the full target list, "copy from another game", "reset to defaults"; atomic JSON writes (temp + rename).
4. Self-verify: unit tests — JSON round-trip, merge precedence, analog state machine, multi-descriptor merge. Flag-gate the probe screen. Tag `phase-3` → smoke green.

### [HUMAN GATE 7] — Remaps on device

Configure different full layouts for two games (e.g., N64 with D-pad→stick + C-spread; SNES standard); verify each holds and Menu opens the RetroFork menu. Hand-edit one `remap.json` in a text editor (swap A/B), relaunch, confirm it applied. **Report per item + Diagnostics input lines if anything misfires.**

---

## Phase 4 — Configurable viewport

1. Game renders in LibretroDroid's `GLRetroView`; control placement at the layout level — container-driven bounds (anchor, height %, X/Y offset); the core letterboxes within them.
2. Presets Full / Top ⅔ / Top ½ + drag-and-resize edit mode from the in-game menu; persisted per-orientation; global default + per-game override via the `viewport` block.
3. When a connected pad's descriptor matches `docs/taco-buttons.json` → default new games to **Top ⅔ portrait**.
4. Confirm the touch overlay (`lemuroid-touchinput`) stays suppressed while a gamepad is connected; fix if not.
5. Self-verify: bounds-math unit tests (presets × orientations × clamping). Tag `phase-4` → smoke green.

### [HUMAN GATE 8] — Viewport on device

Clip the Taco on: gameplay fully visible above it in portrait; adjust via drag editor; set a different viewport for a second game; rotate out and back. **Report fit + any aspect/dead-zone weirdness.**

---

## Phase 5 — Hardening & final

1. Sync conflict UX: both-sides-changed → keep-newer + snackbar naming the loser.
2. Reject `version > 1` configs with a clear message.
3. Ensure the **release**-signed build is what `latest` serves and re-test OneDrive sign-in on it specifically (MSAL is registered against the release signature).
4. **[HUMAN GATE 9] — Regression matrix** (Claude Code prints the checklist): one game per core in use (SNES, GBA, N64, PSX, PSP) × {save→sync→restore, state round-trip, per-game remap, viewport}. Report; fixes land per red, affected gate re-runs.

---

## Failure playbook

- **App crashes on device** → Diagnostics screen → Share crash file into the session. If the app won't open at all: Files app → `Emulation/logs/` → share `crash-*.txt` directly.
- **CI red** → Claude Code reads its own Actions logs; the human is never a log courier.
- **Native crash** (core segfaults — no Java stack trace, diagnostics silent): rare here since this project never modifies native code. First move: reproduce on the emulator smoke workflow and pull its logcat artifact. If it only reproduces on-device, this is the one scenario where borrowing any computer for an hour of adb is the honest answer — the plan does not pretend otherwise.
- **Stale-build confusion** → always check the on-screen build number against the latest Actions run before reporting a bug.

## Pace expectations

Each device cycle ≈ 5 minutes (download → install → test). Phases 0–2 track the desktop plan; the input and viewport phases run ~1.5× longer because their feedback is inherently on-device. Usable build (storage + sync) after roughly two weekends of sessions; fully done in about a month of hobby pace.

## Appendix — Verified repo facts (master, July 2026; re-confirm before relying)

- Upstream release 1.17.0 (Apr 2026); active, single primary maintainer; GPL-3.0 — private modification and sideloading are unrestricted; a private repo satisfies personal-use obligations trivially.
- Modules: `lemuroid-app`, `lemuroid-app-ext-free` / `-ext-play`, `lemuroid-touchinput`, `retrograde-app-shared` (incl. `lib.storage.DirectoriesManager`, `lib.savesync.SaveSyncManager`), `retrograde-util`, `lemuroid-metadata-libretro-db`, `lemuroid-cores` (submodule, prebuilt cores).
- Free flavor's `SaveSyncManagerImpl` is a no-op stub (`isSupported() = false`); play flavor's is ~333 lines (provider-agnostic sync core + `DriveFactory`, 51 lines + sign-in activity) — the OneDrive porting template.
- ~97.6% Kotlin, Gradle Kotlin DSL; app-level work never touches C++/NDK.
- Graph: 4 MB simple-upload ceiling; `fileSystemInfo.lastModifiedDateTime` required on upload for faithful sync. MSAL: no Play-services dependency; Android redirect = package name + base64 cert signature hash.
