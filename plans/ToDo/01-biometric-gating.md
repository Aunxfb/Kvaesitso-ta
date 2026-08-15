---
title: Biometric / Secure Lockscreen Gating (Plan 1)
status: in_progress
last_updated: 2026-08-15
harness: plain
---

# Biometric / Secure Lockscreen Gating

## Goal

Give the user configurable, opt-in gates that require device authentication (biometric and/or PIN/pattern/password via the device credential) before certain launcher actions run. Two gated actions in v1:

1. **Revealing hidden items** — the existing "reveal hidden apps" button/sheet (`HiddenItemsSheet`) becomes auth-gated when the setting is enabled.
2. **Launching specific apps** — an app the user marks as "require auth to launch" will not start until the device credential is verified.

The gate uses the platform credential (biometric + device-credential fallback), never a stored in-app password. Auth is fail-closed: if the device has no secure credential configured, gated content stays hidden and the settings screen tells the user why.

## Non-Goals

- No secret tags / auth-gated categories (deferred, see Decisions Log).
- No encryption of hidden-item metadata in the DB. This is a UI gate + deterrent, not encryption (user explicitly chose option (a)).
- No own password/vault; the device credential is the only secret.
- No gating of the "Hidden Items" *settings screen* itself in v1 (only the reveal action and app launches are gated).
- No work-profile / private-space auth changes; those already use OS-delegated unlocking.
- No per-app auth for files, shortcuts, contacts, or any non-app searchable — only `Application` items (apps) in v1.

## Context and References

- Existing hidden-items feature: `VisibilityLevel` enum (`data/searchable/.../searchable/VisibilityLevel.kt`), persisted via `SavableSearchableRepository.upsert(searchable, visibility)`; reveal UI in `app/ui/.../launcher/sheets/HiddenItemsSheet.kt` (`HiddenItemsSheet(expanded, items, onDismiss)`), opened by `LauncherBottomSheetManager.showHiddenItemsSheet()` (`.../sheets/LauncherBottomSheetManager.kt:63`) from `LauncherSearchBar.kt` lines 82–97.
- Per-app visibility dropdown already exists in the customize sheet: `CustomizeSearchableSheet.kt` lines 145–269 (the `VisibilityLevel` dropdown), persisted via `DisposableEffect` at lines 271–277 through `CustomizeSearchableSheetVM.setVisibility` (lines 62–64).
- Hidden Items settings screen (list + per-item visibility controls): `app/ui/.../ui/settings/hiddenitems/HiddenItemsSettingsScreen.kt` and `HiddenItemsSettingsScreenVM.kt`.
- Settings route registration pattern: `app/ui/.../ui/settings/SettingsActivity.kt` — `entry<T>` at ~246–248, string route constant `ROUTE_*` in companion (~432), mapping in `getStartRoute` (~419). Hidden Items uses `ROUTE_HIDDEN_ITEMS = "settings/search/hiddenitems"`.
- **Launch chokepoints** (all must be gated for per-app launch):
  1. `SearchableItemVM.launch(context, bounds)` — `app/ui/.../launcher/search/common/SearchableItemVM.kt:128` (covers drawer grid/list, search, favorites bar, favorites widget, calendar widget, hidden items sheet, app-details "Launch").
  2. `SearchVM.launchBestMatchOrAction(context)` — `app/ui/.../launcher/search/SearchVM.kt:143–153` (keyboard enter / launch-on-enter).
  3. `LaunchComponent.onActivate(...)` — `app/ui/.../launcher/scaffold/components/LaunchComponent.kt:42–57` (swipe gesture configured with an app).
  4. Defense-in-depth: `LauncherApp.launch(context, options)` — `data/applications/.../applications/LauncherApp.kt:147–167`. (Optional; see Task T9.)
- Profile filtering: `AppRepositoryImpl` (`data/applications/.../applications/AppRepository.kt`) only surfaces apps of *unlocked* profiles; `Application.user: UserHandle` identifies profile. Not needed for v1 gating but relevant to how apps are listed.
- `Application` interface: `core/base/.../search/Application.kt:15` (has `key`, `label`, `componentName`, `user`, `isPrivate`). `LauncherApp.key` format `app://<pkg>:<activity>` (`LauncherApp.kt:91–94`).
- Biometric dependency: **not present**; must add `androidx.biometric:biometric:1.x` to `gradle/libs.versions.toml` and `app:ui`/`app:app` `build.gradle.kts`. `minSdk = 26` (biometric 1.1 supports API 23+).
- Settings pattern: `LauncherSettingsData.kt` (schemaVersion currently 6), settings class e.g. `core/preferences/.../preferences/ui/SearchUiSettings.kt`, Koin `factory { ... }` in `core/preferences/.../preferences/Module.kt`, migrations in `core/preferences/.../preferences/migrations/`.
- Constraints:
  - `minSdk = 26`, compile/target SDK 36. Device-credential fallback must be offered (`setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)`).
  - Never hard-edit translation files; all new UI strings go in `core/i18n/.../values/strings.xml` (English source only).
  - Follow the repo's Koin wiring: new services singletons registered in a `Module.kt` and added to `LauncherApplication.kt` `startKoin` list.

## Verification

- Full build: `.\gradlew.bat assembleDefaultDebug` → BUILD SUCCESSFUL.
- Unit tests: `.\gradlew.bat test` → green.
- Manual checks listed per task; the executor must capture output/exit codes, not assert from memory.

## Tasks

- [x] **T1: Add biometric dependency** — Added `androidx-biometric = "1.1.0"` to `gradle/libs.versions.toml`; `implementation(libs.androidx.biometric)` placed in the new `services:authgate/build.gradle.kts` (the prompt is hosted by the service, not by `app:ui`, so the dependency lives there; `app:ui`/`app:app` only depend on `:services:authgate`).
  - Depends on: none
  - Verify: user-run `.\gradlew.bat :services:authgate:assembleDebug` → BUILD SUCCESSFUL. (Library modules have no flavors; task is `assembleDebug`, not `assembleDefaultDebug`.)

- [x] **T2: Add settings model for auth gating** — `LauncherSettingsData.kt` now has `authGateHiddenItems: Boolean = false`, `authGateLaunchEnabled: Boolean = false`, `authSessionTimeoutMinutes: Int = 0`; `schemaVersion` bumped to `7`. `Migration7.kt` created (pattern: `Migration6.kt`), registered in `LauncherDataStore.kt` migrations list.
  - Depends on: none
  - Verify: user-run `.\gradlew.bat :core:preferences:testDebugUnitTest` passes.

- [x] **T3: Auth gate service + settings class** — 
  - `core/preferences/.../preferences/ui/AuthGateSettings.kt`: `gateHiddenItems`, `gateLaunchEnabled`, `sessionTimeout` flows + setters; `factory { AuthGateSettings(get()) }` in `preferences/Module.kt`.
  - New module `services:authgate` with `AuthGateService` interface + `AuthGateServiceImpl`. Signature differs slightly from plan: `requireAuth(context, title, subtitle)` (localized strings passed by callers) instead of `requireAuth(reason, context)`, since BiometricPrompt needs title/subtitle and the service has no string resources. `isLaunchGated(searchable)` added as a convenience used by the launch chokepoints. Fail-closed `canAuthenticate` check; `BIOMETRIC_WEAK or DEVICE_CREDENTIAL` on API 28+, `BIOMETRIC_WEAK` + negative button on API 26-27.
  - Wired: `services:authgate/Module.kt` (`authGateModule`), `settings.gradle.kts` `include(":services:authgate")`, `LauncherApplication.kt` import + `startKoin` list, `app:ui` + `app:app` build deps.
  - Unit test `AuthGateServiceImplTest` covers `isAuthorized` timeout semantics (0 → always false; 5 with fake clock → true within window, false after).
  - Depends on: T1, T2
  - Verify: user-run `.\gradlew.bat :services:authgate:assembleDebug` and `.\gradlew.bat :services:authgate:testDebugUnitTest`.

- [x] **T4: Per-app "require auth" flag** — `CustomAttributeType.Auth("auth")`; `CustomAttrsDao` gains `getAuthRequiredKeys(): Flow<List<String>>` + `setAuthRequired(key)` / `clearAuthRequired(key)`; `CustomAttributesRepository` exposes `getAuthRequiredKeys(): Flow<Set<String>>` and `setAuthRequired(searchable, required)`. `AuthGateService` delegates to the repository. No Room migration needed (CustomAttributes table already exists).
  - Depends on: T3
  - Verify: user-run `.\gradlew.bat :data:customattrs:assembleDebug` and `:data:database:assembleDebug` green.

- [x] **T5: Gate the hidden-items reveal** — `LauncherSearchBar.kt`: when `gateHiddenItems` is on, reveal requires `authGateService.requireAuth(...)` (title/subtitle from `auth_required_title`/`auth_required_hidden_items_subtitle`); on failure a Toast (`auth_required_failed`) is shown. When off, behavior unchanged.
  - Depends on: T3
  - Verify: manual (user-run) — see Handoff.

- [x] **T6: Gate per-app launches** — All three chokepoints gated when `gateLaunchEnabled` AND key in `authRequiredKeys` AND target is an `Application`:
  - `SearchableItemVM.launch`: pre-launch coroutine checks `requireAuth` (session via `isAuthorized()` inside `requireAuth`), then launches + reports usage.
  - `SearchVM.launchBestMatchOrAction`: same check before `bestMatch.launch`.
  - `LaunchComponent.onActivate`: `authGateService.isLaunchGated(searchable)` + `requireAuth`; on failure `state.reset()` and return.
  - Both VMs cache `authRequiredKeys`/`gateLaunchEnabled` as `StateFlow`s via `stateIn(Eagerly)`.
  - Depends on: T3, T4
  - Verify: manual (user-run) — see Handoff.

- [x] **T7: Settings screen + UI for toggles and app list** — New `app/ui/.../ui/settings/authgate/AuthGateSettingsScreen.kt` + `AuthGateSettingsScreenVM.kt`:
  - `SwitchPreference` for `gateHiddenItems`, `SwitchPreference` for `gateLaunchEnabled`, `ListPreference` for session timeout (0/1/5/15).
  - App list with per-app `Switch` (via `Preference` + `controls`) and a summary of "N apps require auth".
  - **Setup-gating:** enabling either gate checks `KeyguardManager.isDeviceSecure()`; if not secure, shows a blocking `AlertDialog` with action to open `Settings.ACTION_SECURITY_SETTINGS` and does not enable the gate.
  - Per-app toggle also added to the customize sheet (`CustomizeSearchableSheet`) per Decisions Log Q10.
  - Route `AuthGateSettingsRoute` registered in `SettingsActivity.kt` (entry + `getStartRoute` + `ROUTE_AUTH_GATE = "settings/security"`); "Security" entry added to `MainSettingsScreen.kt` with `lock_24px`.
  - Depends on: T2, T3, T4
  - Verify: user-run `.\gradlew.bat :app:ui:assembleDebug` → BUILD SUCCESSFUL; manual navigation + setup dialog on a device without a PIN.

- [x] **T8: New UI strings (English source only)** — Added `preference_screen_security(_summary)`, `preference_auth_gate_*`, `auth_gate_session_timeout_*`, `auth_gate_apps(_summary)`, `auth_required_title/hidden_items_subtitle/launch_subtitle/failed`, `auth_setup_*`, `customize_item_auth_required` to `core/i18n/.../values/strings.xml`. No `values-*` files touched.
  - Depends on: T5–T7 (string names)
  - Verify: user-run `.\gradlew.bat :core:i18n:assembleDebug`.

- [x] **T9 (defense-in-depth, optional): Gate at model level** — **Skipped, documented.** Gating inside `LauncherApp.launch` would require `data:applications` (or `core:base`'s `Application` model) to depend on `services:authgate`, violating the repo's dependency direction (`services/*` hold business logic; `data/*` implement interfaces). All current launch paths already funnel through the three gated UI chokepoints; the plan explicitly makes this optional. Revisit only if a new ungated caller appears.
  - Depends on: T3 (optional)
  - Verify: n/a (skipped with reason).

## Decisions Log

- 2026-08-15: Scope = gate hidden-items reveal + per-app launch only. Secret tags deferred. — User Q11.
- 2026-08-15: Session semantics configurable, default `0` (auth every time). — User Q9.
- 2026-08-15: Both surfaces for managing auth apps: per-app toggle in customize sheet AND a settings-managed list. — User Q10.
- 2026-08-15: Flag-gate only; no DB encryption. — User Q4.
- 2026-08-15: Device-credential fallback allowed (biometric OR PIN/pattern/password). — User Q3.
- 2026-08-15: Fail-closed when device has no secure credential; settings screen gates enabling. — User Q2.
- 2026-08-15: Only `Application` items are gated in v1 (not files/contacts/etc).

## Blockers

- none

## Handoff Notes

- All nine tasks implemented as of 2026-08-15 (T9 skipped with documented reason). All Gradle verification must be run by the user — agent-session Gradle invocations hang (see AGENTS.md). Commands to run:
  - `.\gradlew.bat :services:authgate:assembleDebug :services:authgate:testDebugUnitTest`
  - `.\gradlew.bat :core:preferences:testDebugUnitTest :data:customattrs:assembleDebug :data:database:assembleDebug :core:i18n:assembleDebug`
  - `.\gradlew.bat assembleDefaultDebug`
- Deviations from the draft plan:
  1. `AuthGateService.requireAuth` signature is `(context, title, subtitle)` not `(reason, context)` — localized strings come from callers since the service module has no string resources.
  2. Biometric dependency lives in `services:authgate` (the module hosting the prompt), not `app:ui`.
  3. Verify commands corrected for library modules (no flavor suffix): `assembleDebug`/`testDebugUnitTest`, not `assembleDefaultDebug`/`testDefaultDebugUnitTest`.
  4. T7 also adds the per-app toggle to the customize sheet (Decisions Log Q10 was already in the plan's decisions, made explicit in implementation).
- Manual checks pending (user): T5 reveal gating, T6 launch gating (drawer/search/favorites/gesture), T7 setup dialog on a device without a PIN. Record outcomes here when run.
