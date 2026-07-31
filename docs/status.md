# RetroFork — Session Status

> Living state file. Read this and `PLAN.md` at the start of every session.
> Update and commit before every session ends.

**Last updated:** 2026-07-31 (session 1)

---

## Current phase

**Phase 0 — Import, rebrand, CI foundation** — in progress.

## Repo / branch conventions

- Working branch: **`claude/plan-status-setup-4zwven`** (the cloud-session harness pins
  pushes to this branch; `PLAN.md` says "work on `main`" — the branch name is the only
  deviation, everything else follows the plan). All CI workflows trigger on this branch
  as well as `main`, so promoting later is a no-op.
- `upstream` remote = `https://github.com/Swordfish90/Lemuroid` (full history fetched, so
  future rebases work). Branch is based on upstream `master` @ `53752bf2`.
- Commit prefix: `[phase-N]`.
- `lemuroid-cores` stays a submodule pointing at upstream `LemuroidCores`
  (`fee2e824`) — prebuilt cores, never modified, never vendored into this repo.

## Done

- [x] **Gate 0** — private repo created, session connected, phone ready (reported by human).
- [x] Upstream Lemuroid imported with full history + `upstream` remote.
- [x] `PLAN.md` at repo root, `docs/status.md` (this file).

## In flight

- Phase 0 rebrand + CI workflows.

## Next

- [ ] **[HUMAN GATE 1]** Secrets bootstrap (see `PLAN.md`).
- [ ] **[HUMAN GATE 2]** Baseline build on device.

## Verified repo facts (session 1, 2026-07-31)

Re-verified against the checked-out source, not assumed:

- **Flavor dimensions:** `opensource` (`free`, `play`) × `cores` (`bundle`, `dynamic`).
  Build types: `debug`, `release`.
- **Target variant for RetroFork: `freeBundle`** → tasks `assembleFreeBundleDebug` /
  `assembleFreeBundleRelease`. `bundle` embeds the cores in the APK, so no Play dynamic
  delivery and no runtime core download — the right choice for a sideloaded, Play-free fork.
- Upstream `applicationId` = `com.swordfish.lemuroid`, `versionName` `1.17.0`,
  `versionCode` 252; debug build type appends `.debug` / `-DEBUG`.
- App label comes from `resValue("string", "lemuroid_name", …)` declared **per build type**
  in `lemuroid-app/build.gradle.kts` (not from a `strings.xml`), consumed by
  `AndroidManifest.xml` (`android:label`) and `tv/channel/ChannelHandler.kt`.
- Upstream `release` signing config points at `$rootDir/release.jks` with hardcoded
  credentials and **fails the build when the file is absent** — replaced with an
  env-driven config that falls back to the debug keystore (see Phase 0 notes).
- Modules present as the Appendix describes: `lemuroid-app`, `lemuroid-app-ext-free` /
  `-ext-play`, `lemuroid-touchinput`, `retrograde-app-shared`, `retrograde-util`,
  `lemuroid-metadata-libretro-db`, `baselineprofile`, `bundled-cores` (from submodule).
- Free flavor `SaveSyncManagerImpl` is the no-op stub (Phase 2 replaces it).
- JDK 17 target; Gradle Kotlin DSL; configuration cache on.

## Open questions

- None blocking.
