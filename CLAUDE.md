# Rules for AI agents in RetroFork

A personal fork of Lemuroid for a phone with a clip-on controller. `PLAN.md` holds the plan and its
human gates; `docs/status.md` holds where things stand and what was learned. Read both before
starting, and update `docs/status.md` before you finish.

## Building and shipping

- **A push to `main` publishes.** `build.yml` replaces the APK on the rolling `latest` release, which
  is what gets installed on the phone. Merge only when the owner says so.
- **Never run `build.yml` by hand on a branch.** It would replace that release with unmerged work.
- `pull-request.yml` compiles, tests and lints a pull request and publishes nothing. It also draws
  the main screens (`ScreenPicturesTest`); look at them after a visible change.
- The version counts itself. Never bump it by hand.
- This repo is public. Keep tokens, client ids and private details out of it.

## Look and wording

The owner's apps share a style guide. Here it means:

- **Banner:** 58dp, a 36dp icon, "RetroFork" 24, version 11, tagline 12 ("Retro games with over
  screen control", exactly those words; it shrinks to 10 to fit a narrow phone, then hides). Library, Search and Settings on the right, settings last,
  44dp with 20dp icons. It looks the same on every page, and there is no bottom bar.
- **Icons** in the banner are the shared line icons in `RetroForkIcons.kt`: 24 grid, 1.75 stroke.
- **Settings:** Appearance first, About folded and last. Page titles 24, section headings 20. A page
  inside Settings starts with "Back to Settings".
- **Appearance** offers Light, Dark, System, in that order.
- **Anything that clears work asks first.** Use `ConfirmResetDialog`: the title is the question and
  the red button names the action.
- **Messages** go through `displayToast`, never `Toast` directly: a toast is hidden by the pad.
- **Colours** come from the theme or `IconScreen`, never a literal.
- Buttons are at least 44dp, reachable with a controller as well as by touch, and nothing may sit
  under the pad: use `clipOnPadPadding()` for anything outside the main scaffold.

## Code

- ktlint runs on every module; the line limit is 120.
- When a string's meaning changes, give it a new key, so old translations don't show.
- The TV interface (`tv/`) is separate and shares only strings and view models with the phone's.
- Never add ROMs, BIOS files or cores to the repo.
