---
title: AI Auto-Categorization of Apps (Plan 2)
status: draft
last_updated: 2026-08-15
harness: plain
---

# AI Auto-Categorization of Apps

## Goal

Let the user opt into an LLM-based feature that automatically assigns tags (the launcher's "categories") to installed apps that currently have no tags. The backend is any OpenAI-compatible Chat Completions endpoint. The user configures: base URL, model, API key (optional; some local endpoints need none), request payload richness (label + package name always; optional description / store link when available), tag policy (existing tags only vs. allow new-tag creation), protection of manually-tagged apps, max tags per app, apply mode (auto-apply vs. staged suggestions), the run schedule (periodic interval, on-install, manual "categorize now" button), and whether to allow insecure TLS (self-signed certs) for the endpoint.

Tagging never overwrites a manually-assigned tag unless the user enabled that. The default `allowNewTags` is OFF; default candidate set is existing tags only.

## Non-Goals

- No native Anthropic/Claude adapter in v1 — only OpenAI-compatible endpoints (Claude reached via OpenAI-compatible gateways). — User Q6.
- No review-queue UI in v1 (apply mode is configurable but "auto" is the shipped default; staged suggestions mode is a stretch goal — see Task T8). — User Q12.
- No sending of icons, screenshots, usage data, or anything beyond label + package name + (opt-in) description/store link. — User Q7.
- No tagging of hidden apps, work-profile or private-space apps; only visible primary-profile apps. — User Q13.
- No on-device model inference; requires network + user-provided endpoint.
- Not changing the existing manual tag UI flows.

## Context and References

- Tag system: Room table `CustomAttributes` (key/type/value/id) — `data/database/.../entities/CustomAttributeEntity.kt`; DAO `data/database/.../CustomAttrsDao.kt` (getAllTags, getItemsWithTag, setItemsWithTag, addTag, deleteTag, renameTag). TagsService `services/tags/.../TagsService.kt` + `TagsServiceImpl`; repository `data/customattrs/.../CustomAttributesRepository.kt` (setTags, addTag, getTags, getAllTags).
- Apps as searchables: `Application` interface `core/base/.../search/Application.kt:15`; `LauncherApp` `data/applications/.../applications/LauncherApp.kt` (label via `launcherActivityInfo.label`, key format `app://<pkg>:<activity>` lines 91–94). **No `description` / `storeCategory` field exists** on the app model (exploration confirmed) — so "description / store link if available" must come from `getStoreDetails(context): StoreLink?` (`Application.kt:48`) and `ActivityInfo`/app-info lookups. Store link is the practical "if available" datum.
- AppRepository enumeration + profile filtering: `data/applications/.../applications/AppRepository.kt` — `findMany(): Flow<ImmutableList<Application>>` (line 40); profile gating internal to `AppRepositoryImpl` (only unlocked profiles' apps surface; `ProfileManager.unlockedProfiles`).
- **Untagged-app detection does not exist.** Required new query. CustomAttributes has no index on `type`; `Searchable` table (`SavedSearchableEntity.kt`) stores `type='app'` for apps. Proposed: add to `CustomAttrsDao` a query returning all `key`s having a `type='tag'` row, and a companion returning all app keys with no tag row (JOIN `Searchable` type='app' with `CustomAttributes` type='tag'), OR compute the difference in the repository from `appRepository.findMany()` minus `getAllTaggedKeys()`. Prefer the DAO query if the schema supports it; otherwise repository-side diff (apps count is small).
- Periodic worker template (copy exactly): `data/currencies/.../ExchangeRateWorker.kt` (plain `CoroutineWorker`, own `HttpClient`, `CrashReporter.logException`, `Result.retry()`); worker enqueue/cancel `data/currencies/.../CurrencyRepository.kt` lines 111–123 (`enableCurrencyUpdateWorker`/`disableCurrencyUpdateWorker`, `enqueueUniquePeriodicWork`, `ExistingPeriodicWorkPolicy`); reactive enable/disable on settings changes: `data/unitconverter/.../UnitConverterRepository.kt` lines 38–50 (`settings.map{...}.distinctUntilChanged().collectLatest`). For Koin DI inside a worker use the weather pattern: `data/weather/.../WeatherRepository.kt` lines 203–261 (`KoinComponent`, `by inject()`).
- HTTP client pattern: `data/weather/.../openweathermap/OpenWeatherMapApi.kt` lines 142–174 (`HttpClient { install(ContentNegotiation) { json(Json.Lenient) } }`, `defaultRequest`, `get{...}.body()`). `Json.Lenient` config: `core/shared/.../serialization/Json.kt` (ignoreUnknownKeys, lenient, coerceInputValues).
- **TLS for self-signed endpoints (net-new in repo):** Ktor client uses the OkHttp engine (`ktor-client-okhttp`). To trust self-signed certs, configure the engine per-client with `HttpClient(OkHttp) { engine { config { sslSocketFactory(<trust-all SSLContext>.socketFactory, <trust-all TrustManager>); hostnameVerifier { _, _ -> true } } } }` — a permissive `X509TrustManager` + `SSLContext` with `TrustManager[] { trustAll }`. Only applied when the `aiTaggingAllowInsecureTls` setting is true; default client stays stock. Security caveat must be surfaced in the UI (MITM risk). `usesCleartextTraffic=true` already lets `http://` endpoints work without any TLS change.
- Dependencies available: Ktor bundle (`gradle/libs.versions.toml` L139), kotlinx-serialization, WorkManager `2.11.2`, coroutines `1.11.0`, Koin `4.2.1`.
- Settings pattern: `LauncherSettingsData.kt` (schemaVersion currently 6; append new fields, bump to 7, add `Migration7` registered in `LauncherDataStore.kt`), settings class in `core/preferences/.../preferences/*/*Settings.kt` + `factory{}` in `preferences/Module.kt`. Backup via `BaseSettings` covers new fields automatically.
- Settings route pattern: `app/ui/.../settings/SettingsActivity.kt` — `entry<T>`, `ROUTE_*` constant, `getStartRoute`. Tags settings screen `app/ui/.../settings/tags/TagsSettingsScreen.kt` — "New tag" button at lines 111–126 is the slot for a "Run AI categorization now" button; VM `TagsSettingsScreenVM.kt`.
- Module wiring: `settings.gradle.kts` `include(...)` + `LauncherApplication.kt` import + `startKoin` list (pattern per `services/tags`).
- Constraint: never edit `values-*` translated strings; English source only in `core/i18n/src/main/res/values/strings.xml`.

## Verification

- Full build: `.\gradlew.bat assembleDefaultDebug` → BUILD SUCCESSFUL.
- Unit tests: `.\gradlew.bat test` → green.
- Manual smoke test with a real endpoint (e.g. `https://api.openai.com/v1` or a local Ollama `http://localhost:11434/v1`) — executor must capture output.
- Existing `data:currencies` worker remains green after any WorkManager-related edits.

## Tasks

- [ ] **T1: Settings model + migration** — Append to `LauncherSettingsData.kt`: `aiTaggingEnabled: Boolean = false`, `aiTaggingBaseUrl: String = "https://api.openai.com/v1"`, `aiTaggingModel: String = "gpt-4o-mini"`, `aiTaggingApiKey: String = ""` (optional; blank allowed), `aiTaggingAllowNewTags: Boolean = false`, `aiTaggingProtectManualTags: Boolean = true`, `aiTaggingMaxTags: Int = 1`, `aiTaggingIncludeStoreLink: Boolean = false`, `aiTaggingIntervalHours: Int = 168` (weekly), `aiTaggingRunOnInstall: Boolean = false`, `aiTaggingApplyMode: Int = 0` (0 = auto-apply, 1 = staged suggestions), `aiTaggingAllowInsecureTls: Boolean = false`. Bump `schemaVersion` 6 → 7, add `Migration7` (pattern `Migration6.kt`), register in `LauncherDataStore.kt`.
  - Depends on: none
  - Verify: `.\gradlew.bat :core:preferences:testDefaultDebugUnitTest` green; migration test mirrors existing pattern.

- [ ] **T2: LLM settings class + Koin** — New `core/preferences/.../preferences/ai/AiTaggingSettings.kt`: typed Flow getters + setters for every field above (mirror `WeatherSettings` pattern). Register `factory { AiTaggingSettings(get()) }` in `preferences/Module.kt`.
  - Depends on: T1
  - Verify: `.\gradlew.bat :core:preferences:assembleDefaultDebug` → BUILD SUCCESSFUL.

- [ ] **T3: New data module `data:aitags`** — `settings.gradle.kts` `include(":data:aitags")`; module `build.gradle.kts` with `implementation(libs.bundles.ktor)`, `implementation(libs.androidx.work)`, `implementation(libs.kotlinx.coroutines.android)` (check exact accessors in `libs.versions.toml`), serialization plugin, and project deps on `:core:base`, `:core:preferences`, `:data:database`, `:data:customattrs`, `:data:applications`, `:data:searchable`, `:services:tags`, `:core:crashreporter`. `Module.kt` (`aiTagsModule`) with Koin definitions. Register in `LauncherApplication.kt` (import + `startKoin` list).
  - Depends on: T2
  - Verify: `.\gradlew.bat :data:aitags:assembleDefaultDebug` → BUILD SUCCESSFUL (module compiles with no code yet).

- [ ] **T4: Untagged-apps query + repository** — Add DAO methods to `data/database/.../CustomAttrsDao.kt`: `getAllTaggedKeys(): Flow<List<String>>` (SELECT DISTINCT `key` FROM CustomAttributes WHERE type='tag') and, if schema allows, a JOIN query for app keys without tags (`Searchable` type='app' NOT IN tagged keys). Add repository methods in `CustomAttributesRepository` (or a new `AiTaggingRepository`): `suspend fun getUntaggedApps(): List<Application>` = `appRepository.findMany().first()` minus tagged keys, filtered to `user` of the primary profile and excluding `VisibilityLevel.Hidden` apps (query `searchableRepository` for hidden keys via `getKeys(maxVisibility = Hidden)`).
  - Depends on: T3
  - Verify: unit test in `:data:customattrs` or `:data:aitags` with in-memory Room DB — insert tagged + untagged apps, assert only untagged+visible+primary-profile apps returned. `.\gradlew.bat :data:customattrs:testDefaultDebugUnitTest` green.

- [ ] **T5: OpenAI-compatible API client** — In `data:aitags`, `ChatCompletionsApi.kt` (mirror `OpenWeatherMapApi` structure): `@Serializable` DTOs for `/chat/completions` request (`model`, `messages`, `response_format = {"type":"json_object"}`, `temperature`) and response (`choices[0].message.content`). `suspend fun categorizeApps(baseUrl, apiKey, model, batch, allowInsecureTls)`: BatchTagResult`. Client built per-call (or lazy) with `ContentNegotiation { json(Json.Lenient) }`; `Authorization: Bearer <key>` header when key non-blank. **TLS handling:** two client builders — the default stock `HttpClient` and, when `allowInsecureTls` is true, `HttpClient(OkHttp) { engine { config { sslSocketFactory(trustAllSslContext.socketFactory, trustAllManager); hostnameVerifier { _, _ -> true } } } }` with a permissive `X509TrustManager` (see Context and References). Prompt (in code, English): "You categorize Android apps. Return JSON {\"apps\":[{\"package\":\"...\",\"tags\":[\"...\"]}]}. Candidate tags: <existing tags or 'none'>. " + rules (max tags, allow/deny new). Parse with kotlinx.serialization; on JSON/prompt failure return a structured error for the worker to `Result.retry()`. On TLS failure with a self-signed host, the error surfaces clearly in Logcat and as a `Result.retry()` (no silent downgrade).
  - Depends on: T3
  - Verify: `.\gradlew.bat :data:aitags:assembleDefaultDebug` → BUILD SUCCESSFUL. Manual smoke test against a real endpoint (capture response) — see Handoff. Manual smoke test against a self-signed HTTPS endpoint with `allowInsecureTls` on → succeeds; with it off → fails with a certificate error (capture both).

- [ ] **T6: Worker + scheduler (periodic, on-install, manual)** — `AiTaggingWorker` (mirror `WeatherUpdateWorker` KoinComponent style): reads `AiTaggingSettings`; if disabled or no untagged apps → `Result.success()`; else batch ≤50 apps per call (loop over batches), apply tags per `applyMode`. Use `TagsService`/`CustomAttributesRepository.addTag`/`setTags` to write results. `AiTaggingScheduler` (repository): `enablePeriodicWorker()` / `disablePeriodicWorker()` (unique periodic work key `"aitags"`), `requestOneShot()` for manual run and on-install triggers, `ExistingPeriodicWorkPolicy.UPDATE` on interval changes. Reactive enable/disable: collect `aiTaggingEnabled` + `intervalHours` + `runOnInstall` → enqueue/cancel.
  - Depends on: T5, T4
  - Verify: `.\gradlew.bat :data:aitags:testDefaultDebugUnitTest` (scheduler logic with fake settings + fake WorkManager test helper); manual: toggle settings, observe worker enqueue/cancel in Logcat (capture).

- [ ] **T7: On-install trigger** — Subscribe to package installs: use `LauncherApps.Callback` (pattern in `AppRepositoryImpl`) or a `BroadcastReceiver` for `ACTION_PACKAGE_ADDED`. When `runOnInstall` is on and a new app arrives with no tags, enqueue the one-shot worker. Keep the receiver/observer inside `data:aitags` and lifecycle-bound to the setting.
  - Depends on: T6
  - Verify: install an APK with the setting on → worker fires (Logcat evidence); with setting off → no fire.

- [ ] **T8: Staged suggestions (applyMode = 1, stretch)** — New table or reuse `CustomAttributes` with `type='ai_suggestion'` storing key → suggested tag. New DAO methods (list/clear/approve/deny). If done, surface in Tags settings screen as a "Suggested tags" list with per-item accept/reject; accepting calls the normal `addTag` path (which respects `protectManualTags` at apply time). If the executor finds this adds more than ~40% extra scope, implement auto-apply only and log a plan deviation (Rule 4) with the recommendation to defer suggestions.
  - Depends on: T6
  - Verify: if implemented, unit tests for approve/deny; manual accept flow.

- [ ] **T9: Settings UI** — New `AiTaggingSettingsRoute` + `AiTaggingSettingsScreen` registered in `SettingsActivity.kt`, reachable from Search settings (where Tags settings is linked) or its own entry. Fields: enable switch; base URL text field; model text field; API key password field (masked, with "leave blank for local/unsigned endpoints"); allow-new-tags switch; protect-manual-tags switch; max-tags dropdown (1/2/3/5); include-store-link switch; interval dropdown (1h/6h/24h/168h/720h); run-on-install switch; apply-mode dropdown (Auto / Staged suggestions); **allow-insecure-TLS switch** (with a prominent warning that self-signed certs are unverifiable and expose requests to MITM; labeled for self-hosted/experimental backends); "Categorize now" button (calls `requestOneShot()`, shows progress state). All strings to `core/i18n/src/main/res/values/strings.xml` (English only).
  - Also add a "Run AI categorization" button in `TagsSettingsScreen.kt` (after the "New tag" button, lines ~126) that triggers the same one-shot.
  - Depends on: T6 (T8 if staged mode exposed)
  - Verify: `.\gradlew.bat :app:ui:assembleDefaultDebug` → BUILD SUCCESSFUL; manual: enter endpoint+key, toggle on, tap categorize, confirm tags appear; toggling off cancels periodic work.

- [ ] **T10: Documentation (English, docs site)** — Add a short user-guide page under `docs/docs/` describing the AI tagging feature, privacy implications (app labels/package names leave the device when enabled), and provider examples (OpenAI, Ollama, LM Studio, OpenRouter). Link it from the tags concept page. No translation work.
  - Depends on: T9
  - Verify: `npm run docs:build` from `docs/` → success; page renders.

## Decisions Log

- 2026-08-15: OpenAI-compatible only; Claude via gateways. Defaults to ChatGPT (base `https://api.openai.com/v1`, model `gpt-4o-mini`). — User Q6.
- 2026-08-15: Payload = label + package name always; store link optional (toggle). No description field exists on the app model. — User Q7.
- 2026-08-15: Tag policy configurable: existing-only default; allow-new-tags toggle; protect-manual-tags toggle; max-tags configurable (default 1). — User Q8.
- 2026-08-15: Triggers = periodic (default weekly) + on-install + manual button, each configurable. — User Q5.
- 2026-08-15: Apply mode configurable, default auto-apply; staged suggestions = stretch goal. — User Q12.
- 2026-08-15: Eligible = visible primary-profile apps only; exclude hidden, work/private-profile, already-tagged. — User Q13.
- 2026-08-15: `INTERNET` permission already present; no new manifest permission required. Cleartext already enabled (`usesCleartextTraffic=true`), so local `http://` endpoints work.
- 2026-08-15: Allow-insecure-TLS (self-signed HTTPS) support added as an explicit opt-in setting (`aiTaggingAllowInsecureTls`, default off), implemented via a trust-all OkHttp engine config in the API client. — User request (folded into plan).

## Blockers

- none

## Handoff Notes

- Draft plan; not yet executed. All file paths/lines verified against the repo at draft time (Context and References). Line numbers may shift during implementation — re-grep before editing.
- Open question for implementation time: exact version catalog accessor names for `libs.bundles.ktor`, `libs.androidx.work`, coroutines, and the serialization plugin application in a new module's `build.gradle.kts` — copy from `data/currencies/build.gradle.kts` verbatim.
