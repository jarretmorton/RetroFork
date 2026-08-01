# RetroFork — Session Status

> Living state file. Read this and `PLAN.md` at the start of every session.
> Update and commit before every session ends.

**Last updated:** 2026-08-01 (session 1)

---

## Current phase

**Phase 0 — Import, rebrand, CI foundation — COMPLETE except the emulator smoke test**
(see the BLOCKED section). Gate 1 is done. Waiting on **[HUMAN GATE 2]** (baseline on device),
which is the last thing before Phase 1 starts.

## Where the human picks up

Nothing right now — Phase 1 is in progress. The next stop is **[GATE 3]** (storage on device).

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
- CI timings, so nobody thinks a run has hung: `assembleFreeDynamic` (debug + R8 release)
  takes **~14 min**; ktlint ~1 min; the checkout with submodules ~40 s.
- **The emulator smoke test does not work here** — see the section below.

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

## Next

- [ ] **[HUMAN GATE 2]** baseline on device — the last thing before Phase 1 surgery.
- [ ] Phase 1 — storage tree + on-device diagnostics (map at the bottom of this file).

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

## Phase 1 map (surveyed, not yet touched)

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
- Nothing else blocking. Gate 1 is the only thing in the way of Phase 1.
