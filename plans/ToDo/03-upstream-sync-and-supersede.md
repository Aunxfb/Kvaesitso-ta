---
title: Merge upstream/main, drop the HowToAI submodule, supersede per-app gating on Android 17.2+
status: in_progress
last_updated: 2026-12-04
harness: plain
---

# Merge upstream, drop HowToAI, supersede per-app gating

## Goal

1. Drop the `HowToAI` git submodule. The same reference tree already lives in the agent's global
   references (`global-refs/HowToAI/...`), so the submodule is a duplicate checkout plus three dead
   links in `AGENTS.md`.
2. Fast-forward the fork to `MM2-0/Kvaesitso:main` (155 commits behind as of 2026-12-04) with a
   merge commit, keeping both local commits.
3. Where upstream's Android 17.2 system app lock is actually **active** for an app, stop
   double-gating that app. Keep the fork's own gate for hidden items and for everything the OS does
   not lock.

The fork's reason to exist is the hidden-items gate. The per-app launch gate is the part upstream
now partly replaces, from Android 17.2 onward.

## Non-Goals

- No rebase. Every sync after this one is `git merge upstream/main`; no force-push, ever.
- No changes under `services/*`. The supersede policy is UI-side so `services/authgate` keeps
  depending only on `core:base` and `core:preferences` interfaces.
- No new settings toggles. The system lock is per-app and lives in the app long-press toolbar.
- No gating of the Hidden Items *settings screen*. Only the reveal action and app launches.
- No push to `origin`. The merge stays local until the user says otherwise.
- No automated upstream-sync workflow in this plan. Specified in
  `plans/ToDo/04-weekly-upstream-sync.md`.

## Context and References

- Remotes: `origin` = `Aunxf/Kvaesitso-ta`, `upstream` = `MM2-0/Kvaesitso`. Branch `main`, clean
  tree at start, `HEAD = e9c57fabc`.
- Fork commits being preserved:
  - `f491121e1` — biometric gating (`services/authgate`, settings screen, custom-attr keys,
    `Migration7`, launch chokepoints).
  - `e9c57fabc` — workspace docs, `AGENTS.md`, `plans/`, `HowToAI` submodule.
- Upstream app lock (commit `6289b379b`, 2026-11-22):
  - `core/applock/src/main/java/de/mm20/launcher2/applock/AppLockManager.kt` — `AppLockState(isSupported, isEnabled)`.
  - `core/applock/src/main/AndroidManifest.xml` — declares `android.permission.LOCK_APPS`.
  - Hard gate: `Build.VERSION.SDK_INT_FULL >= VERSION_CODES_FULL.CINNAMON_BUN_2` (Android 17.2).
  - `AppLockState.isEnabled` is true only when the OS has that package locked.
  - UI entry: `app/ui/src/main/java/de/mm20/launcher2/ui/launcher/search/apps/AppItem.kt` long-press
    toolbar action (`menu_app_lock` / `menu_remove_app_lock`).
  - `PermissionsManager.PermissionGroup.LockApps` request path routes to `RoleManager.ROLE_HOME`.
- Fork gate chokepoints (`app:ui`):
  - `app/ui/src/main/java/de/mm20/launcher2/ui/launcher/scaffold/components/LaunchComponent.kt` — swipe/gesture launch.
  - `app/ui/src/main/java/de/mm20/launcher2/ui/launcher/search/SearchVM.kt` — best-match / launch-on-enter.
  - `app/ui/src/main/java/de/mm20/launcher2/ui/launcher/search/common/SearchableItemVM.kt` — toolbar and list launch.
  - `app/ui/src/main/java/de/mm20/launcher2/ui/launcher/searchbar/LauncherSearchBar.kt` — hidden-items reveal
    (`gateHiddenItems`). **Must not be touched.**
- Per-app toggle: `app/ui/src/main/java/de/mm20/launcher2/ui/launcher/sheets/CustomizeSearchableSheet.kt`
  (`if (searchable is Application)` block, "require auth" switch).
- Device under test runs **Android 17.0**, i.e. below `CINNAMON_BUN_2`. On that device the OS
  reports `AppLockState.Unsupported`, so the supersede branch is **dormant and unexercisable**.
- Planning standard: `global-refs/HowToAI/misc/ai-friendly-planning.md`.

## Verification

Cannot run Gradle from an agent session in this repo: the invocation hangs and deadlocks the
session. Verification is therefore split.

Agent-side (must all pass):

1. `git status` is clean after each task commit.
2. `git submodule status` prints nothing and `.gitmodules` is absent. (The word `HowToAI` still
   appears in `AGENTS.md` and in this plan as a *path* under `global-refs/`; that is intended, not a
   miss.)
3. `git merge-base --is-ancestor upstream/main HEAD` succeeds after Task 2.
4. `git diff --check` reports no whitespace errors.
5. Every new/changed symbol resolves: imports exist for `AppLockManager`, `AppLockState`,
   `collectAsState`, `first`; `app:ui` declares `implementation(project(":core:applock"))`
   (added by upstream's `6289b379b`).
6. The three conflicted files contain no `<<<<<<<`, `=======`, `>>>>>>>` markers.

User-side (blocking, agent cannot run it):

```
.\gradlew.bat assembleDefaultDebug
```

Record the outcome in this plan before marking it done.

## Tasks

### T1 — Remove the HowToAI submodule

Depends on: none.

1. `git submodule deinit -f HowToAI`
2. `git rm -f HowToAI` — stages removal of the gitlink and deletes `.gitmodules` (it has no other entries).
3. `Remove-Item -Recurse -Force .git/modules/HowToAI` — orphaned local clone; recoverable from `Aunxf/HowToAI`.
4. In `AGENTS.md`, rewrite the three `HowToAI` references to `global-refs/HowToAI/...`:
   - Planning workflow bullet (`./HowToAI/misc/ai-friendly-planning.md`).
   - "`HowToAI/` is a git submodule" bullet — replace with a line saying the shared references live
     under the agent's `global-refs`, not in this repo.
   - "Additional References" bullet (`./HowToAI/...`).
5. Commit: `chore: drop HowToAI submodule, point at global refs`.

Done when: `git submodule status` prints nothing, `.gitmodules` absent, and no `./HowToAI/...` path
remains in `AGENTS.md`.

**Status: done** (`f9d4cfa0d`). `.git/modules/HowToAI` deleted; `HowToAI` references now point at
`global-refs/...`.

### T2 — Merge upstream/main

Depends on: T1 (so the merge cannot touch submodule entries).

1. `git fetch upstream --prune`
2. `git merge --no-ff upstream/main -m "merge: upstream MM2-0/Kvaesitso main"`
3. Resolve exactly three conflicts, all "both sides added lines at the same spot":
   - `app/ui/.../search/common/SearchableItemVM.kt` — keep `authGateSettings` + `authGateService`
     **and** `appLockManager`.
   - `app/ui/.../ui/settings/SettingsActivity.kt` — keep the two `authgate` imports **and** the two
     `appshortcuts` imports.
   - `gradle/libs.versions.toml` — take upstream's `androidx-navigation3 = "1.3.0-alpha05"` and
     `androidx-work = "2.12.0"`; keep the fork's `androidx-biometric = "1.1.0"`.
4. Refresh `AGENTS.md` facts against the merged tree: Kotlin `2.3.21` → `2.4.21`, AGP `9.2.1` →
   `9.4.1`, `compileSdkMinor` `0` → `2`. Leave `minSdk`/`compileSdk`/`targetSdk` if unchanged.
5. Commit is the merge commit itself; the `AGENTS.md` refresh rides along.

Done when: no conflict markers anywhere; `git merge-base --is-ancestor upstream/main HEAD` is true;
`git log --oneline -1` shows the merge.

**Status: done** (`12d30cf12`). Three conflicts resolved as above; `AGENTS.md` refreshed to AGP
9.4.1 / Kotlin 2.4.21 / Gradle 9.6.0 / `targetSdk=37`.

### T3 — Supersede the per-app gate when the OS lock is enabled

Depends on: T2.

1. Add `app/ui/src/main/java/de/mm20/launcher2/ui/ktx/AppLock.kt`:

   ```
   suspend fun SavableSearchable.isOsAppLockEnabled(appLockManager: AppLockManager): Boolean {
       if (this !is Application) return false
       return appLockManager.getAppLockState(this).first().isEnabled
   }
   ```

2. At the three launch chokepoints, condition the gate on that helper. Pattern:

   ```
   if (authGateService.isLaunchGated(searchable) && !searchable.isOsAppLockEnabled(appLockManager)) { ... }
   ```

   Guard with `if (searchable is Application)` where the symbol is a `SavableSearchable`; the helper
   only accepts `Application`.
   - `LaunchComponent.kt` — inject `AppLockManager` via Koin, alongside `authGateService`.
   - `SearchVM.kt` — add `private val appLockManager: AppLockManager by inject()`.
   - `SearchableItemVM.kt` — reuse the now-merged `appLockManager` property.

3. Do **not** touch `LauncherSearchBar.kt`. Hidden-item gating is the fork's point and the OS has no
   equivalent.

Done when: the three sites compile by inspection; no reference to `AppLockManager` in `services/`.

**Status: done** (`c75eb0c1b`). Helper is `SavableSearchable.isOsAppLockEnabled(...)` in
`app/ui/.../ui/ktx/AppLock.kt`; returns `false` for non-apps.

### T4 — Hide the per-app switch when the OS owns the lock

Depends on: T2 (T3 is independent but shares the file set).

1. In `CustomizeSearchableSheet.kt`, inside `if (searchable is Application)`:
   - Inject `AppLockManager` (`koinInject`), collect
     `appLockManager.getAppLockState(searchable)` into an `AppLockState`.
   - If `isEnabled`: render nothing for the gate (the long-press toolbar owns it).
   - If `isSupported && !isEnabled`: render the switch plus a subtitle noting the system app lock
     exists but is off for this app.
2. Add one string to `core/i18n/src/main/res/values/strings.xml`, e.g.
   `customize_item_auth_required_system_available` — "The system app lock is available for this app
   but not enabled." Never edit `values-*/` locale files; Weblate owns them.

Done when: switch hidden at `isEnabled`, visible with hint at `isSupported && !isEnabled`, unchanged
otherwise.

**Status: done** (`900ac7d62`). Hint string: `customize_item_auth_required_system_hint`.

### T5 — Verification and handoff

Depends on: T1–T4.

1. Run the agent-side checks in **Verification**.
2. Hand `.\gradlew.bat assembleDefaultDebug` to the user.
3. On success, move this plan to `plans/Implemented/` and set `status: done`.

## Decisions Log

- **Merge, not rebase.** A merge commit needs no force-push, so an unattended sync job could run it
  later. Rebase would be prettier and would force-push on every sync.
- **Predicate is `isEnabled`, not `isSupported`.** Hiding the fork's switch whenever the OS merely
  *supports* locking would silently unprotect apps the user has not locked.
- **Hidden-items gate is exempt.** It is the reason this fork exists and upstream has no equivalent.
  The OS lock protects app launches, not the reveal of hidden items.
- **Policy lives in `app:ui`, not in `AuthGateServiceImpl`.** Keeps `services/*` free of a dependency
  on the concrete `core:applock` implementation.
- **Submodule removal before the merge.** Keeps the merge confined to upstream-owned files.
- **No sync workflow in this plan.** Specified separately in
  `plans/ToDo/04-weekly-upstream-sync.md`.

## Blockers

- Gradle cannot run from an agent session in this repo (documented hang). All build verification is
  user-run.
- Android 17.2 behaviour cannot be tested on the available device (Android 17.0). T3/T4's supersede
  branch is static-review-only until a 17.2 device exists.

## Handoff Notes

- If the merge conflicts outside the three listed files, stop and report — do not improvise a
  resolution for a file not anticipated here.
- `androidx-biometric` is genuinely used (`services/authgate/build.gradle.kts`, `AuthGateServiceImpl`).
  Keep the catalog entry even though upstream has no use for it.
- Upstream added `core/applock` and registers `appLockModule` in `LauncherApplication`; the merge
  wires it with no fork action needed.

## Anti-Patterns

- Do not "fix" the double-gate by deleting `services/authgate`. Hidden items still need it.
- Do not move the supersede check into `AuthGateServiceImpl`.
- Do not resolve the `libs.versions.toml` conflict by keeping the fork's older pins; upstream's
  navigation3 and work versions are required by the merged code.
- Do not push, force-push, or open a PR without explicit approval.

## Quality Checklist

- [x] T1 committed, `HowToAI` gone from tracked files
- [x] T2 merge committed, no conflict markers
- [x] T3 three chokepoints updated, `services/` untouched
- [x] T4 switch hidden at `isEnabled`, hinted at `isSupported && !isEnabled`
- [x] Agent-side checks run and reported
- [ ] `assembleDefaultDebug` run by the user and result recorded
- [ ] Plan moved to `plans/Implemented/`

## Related Documents

- `plans/ToDo/01-biometric-gating.md` — the fork feature this plan preserves.
- `plans/ToDo/02-ai-auto-categorization.md` — unrelated, listed for completeness.

## References

- `global-refs/HowToAI/misc/ai-friendly-planning.md` — authoring and execution standard.
- `core/applock/src/main/java/de/mm20/launcher2/applock/AppLockManager.kt` — upstream state model.
- `6289b379b` — upstream "add support for Android 17.2 app lock".
