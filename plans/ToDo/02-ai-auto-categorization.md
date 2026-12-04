---
title: AI Auto-Categorization of Apps (Plan 2)
status: draft
last_updated: 2026-12-04
harness: plain
---

# AI Auto-Categorization of Apps

## Goal

Let the user opt into an LLM-based feature that assigns tags (the launcher's categories) to installed apps. The backend is any OpenAI-compatible Chat Completions endpoint. Runs are **manual** (a Run button with a progress dialog) plus an optional **on-install** trigger. There is no periodic schedule and no automatic retry.

The user configures base URL, model, API key (optional; local endpoints need none), payload richness (label + package always; store URL optional), new-tag policy, manual-tag protection, composite tagging, max AI tags per app, on-install triggering, and insecure TLS for self-signed endpoints.

## Non-Goals

- No periodic/scheduled runs, no retry of failed or no-match apps, no attempt ledger.
- No staged suggestions / review queue. Runs apply immediately.
- No native Anthropic/Claude adapter; OpenAI-compatible endpoints only.
- No sending of icons, screenshots, usage data, or anything beyond label + package name + (opt-in) store URL.
- No tagging of hidden apps, work-profile apps, or private-space apps.
- No on-device inference.
- No changes to the existing manual tag UI flows.

## Invariants

1. **No app data before a successful probe.** Every run (manual or on-install) performs a non-intrusive preflight with no app names or package names. If it fails, the app list is not sent.
2. **No automatic retries.** A failure ends the run. The user presses Run again. Nothing polls.
3. **Add mode never deletes.** Composite tagging and untagged apps use `addTagIfAbsent` only.
4. **Replace mode is explicit and confirmed.** It runs only when `protectManualTags=false` and `compositeTags=false`, is announced in the run dialog with a count, and only replaces when the model returned at least one valid tag.
5. **Existing tags are canonical.** The resolver matches case-insensitively to the existing tag list first; invented tags are dropped unless new tags are allowed.
6. **No secrets in backups.** The API key lives in Keystore-encrypted prefs, excluded from Android backup and the in-app backup/restore.
7. **Every AI-tagged app has a `Searchable` row.** `getItemsForTag` resolves keys through `Searchable`, and cleanup deletes custom attributes without one.
8. **No silent TLS downgrade.** Verification is on unless the user explicitly enables the trust-all opt-in.

## Context and References

Verified against the repo on 2026-12-04.

- Tags: `data/database/.../entities/CustomAttributeEntity.kt` (key/type/value/id; no provenance today), `data/database/.../CustomAttrsDao.kt`, `data/customattrs/.../CustomAttributesRepository.kt` (setTags, addTag, getAllTags, backup/restore), `data/customattrs/.../CustomAttribute.kt`.
- Apps: `data/applications/.../AppRepository.kt` — `findMany()` returns all installed apps from `LauncherApps`; the `Searchable` table is **sparse** (saved/favorited/customized only) and must not be used as the app list. `LauncherApp` key is `app://<pkg>:<activity>`; `Application.isPrivate` marks private-space apps.
- Hidden keys: `data/searchable/.../SavableSearchableRepository.kt` — `getKeys(minVisibility = Hidden, maxVisibility = Hidden)`. The DAO compares `hidden <= :minVisibility AND hidden >= :maxVisibility`, so both bounds are required; `maxVisibility` alone returns the full range.
- Searchable insert: `SearchableDao.insert` is `OnConflictStrategy.IGNORE`; `SavableSearchableRepository.insert` is fire-and-forget, so add a suspend `insertIfAbsent`.
- WorkManager: `data/currencies/.../CurrencyRepository.kt` (`enqueueUniqueWork`, `ExistingWorkPolicy`), `data/weather/.../WeatherRepository.kt` (`WeatherUpdateWorker` with `KoinComponent` + `by inject()`). WorkManager `2.12.0`; `work-runtime-ktx` is in the catalog.
- HTTP: `data/weather/.../openweathermap/OpenWeatherMapApi.kt` (`HttpClient { install(ContentNegotiation) { json(Json.Lenient) } }`, `defaultRequest`). `Json.Lenient` is in `core/shared/.../serialization/Json.kt`, reachable via `core:base`'s `api(project(":core:shared"))`.
- TLS: Ktor bundle includes `ktor-client-okhttp`. Trust-all is opt-in: `HttpClient(OkHttp) { engine { config { sslSocketFactory(...); hostnameVerifier { _, _ -> true } } } }`.
- Secrets: `EncryptedSharedPreferences` + `MasterKey` are used in `libs/owncloud/.../OwncloudClient.kt` and `libs/nextcloud/.../NextcloudApiHelper.kt`; `androidx.securitycrypto` 1.1.0 is in the catalog.
- Backup: `app/app/src/main/res/xml/full_backup_rules.xml`, `data_extraction_rules.xml` include `datastore/`, `database/`, `sharedpref/`; `core/preferences/.../settings/BaseSettings.kt` exports the whole settings JSON. Exclude the secrets file in both.
- Settings: `core/preferences/.../LauncherSettingsData.kt` (`schemaVersion` is **7**), `Migration7.kt`, `LauncherDataStore.kt`, `WeatherSettings.kt`, `preferences/Module.kt`.
- Database: `data/database/.../AppDatabase.kt` is **version 34**, `exportSchema = true`; migrations under `data/database/.../migrations/`; committed schemas under `data/database/schemas/de.mm20.launcher2.database.AppDatabase/`.
- UI: `app/ui/.../settings/SettingsActivity.kt` (`entry<T>`, `getStartRoute`), `app/ui/.../settings/search/SearchSettingsScreen.kt` (Tags row), `app/ui/.../settings/tags/TagsSettingsScreen.kt` ("New tag" `FilledTonalButton`).
- Module wiring: `settings.gradle.kts`; `app/app/build.gradle.kts` and `app/ui/build.gradle.kts` both need `implementation(project(":data:aitags"))`; `app/app/.../LauncherApplication.kt` needs the Koin module import.
- Docs: `docs/docs/user-guide/concepts/tags.md`, `docs/docs/user-guide/sidebar.ts`.
- Versions: WorkManager `2.12.0`, Koin `4.2.2`, Ktor `3.6.1`, serialization `1.12.0`, coroutines `1.11.0`, Room3 `3.1.0-alpha04`.
- Constraint: never edit `values-*`; English source only in `core/i18n/src/main/res/values/strings.xml`.
- Constraint: **the agent must not run Gradle.** Hand commands to the user; a task stays `blocked` until the user reports the result.

## Settings

In `LauncherSettingsData` (schema 8):

```kotlin
val aiTaggingEnabled: Boolean = false,
val aiTaggingBaseUrl: String = "",
val aiTaggingModel: String = "",
val aiTaggingAllowNewTags: Boolean = false,
val aiTaggingProtectManualTags: Boolean = true,
val aiTaggingCompositeTags: Boolean = false,
val aiTaggingMaxTags: Int = 1,
val aiTaggingIncludeStoreLink: Boolean = false,
val aiTaggingRunOnInstall: Boolean = true,
val aiTaggingInstallDelaySeconds: Int = 120,
val aiTaggingRequestTimeoutSeconds: Int = 180,
val aiTaggingBatchSize: Int = 20,
val aiTaggingAllowInsecureTls: Boolean = false,
val aiTaggingValidationFingerprint: String = "",
val aiTaggingValidatedAt: Long = 0L,
val aiTaggingLastInstallScanAt: Long = 0L,
val aiTaggingLastRunAt: Long = 0L,
val aiTaggingLastRunTagged: Int = 0,
val aiTaggingLastRunTotal: Int = 0,
```

No API key (see secrets). No interval, apply mode, or attempt fields.

- `runOnInstall` defaults true; the UI states that each install sends one request and offers the toggle.
- `installDelaySeconds` default 120 (UI: 1 / 2 / 5 / 15 min), so a newly installed app has settled before the worker looks. Enabling the feature sets `lastInstallScanAt = now`, so only apps installed after opt-in are considered.
- `requestTimeoutSeconds` default 180 (UI: 60 / 120 / 180 / 300). Assumes a slow backend; a timeout is reported, never retried automatically.
- `batchSize` default 20 (UI: 10 / 20 / 50). Smaller batches keep one slow call from stalling a large run.

`AiTaggingSettings` (`core/preferences/.../preferences/ai/`) mirrors `WeatherSettings`; every config setter clears the validation fingerprint. `AiSecrets` (`data:aitags`) uses `EncryptedSharedPreferences` (`ai_secrets.xml`, `MasterKey` AES256_GCM), is not `Backupable`, and is excluded in both backup XMLs.

## Data model

### Tag provenance (DB 34 → 35)

- `CustomAttributeEntity` gains `source: String = "user"` (`@ColumnInfo(defaultValue = "user")`), placed after `id`. Add `CustomAttributeSource` (`User("user")`, `Ai("ai")`). Audit all `CustomAttributeEntity(` call sites; named args preferred.
- `Migration_34_35`: `ALTER TABLE CustomAttributes ADD COLUMN source TEXT NOT NULL DEFAULT 'user'`. Bump `@Database(version = 35)`, register, build, commit the generated `35.json`.
- Manual paths keep writing `user` (default). The manual editor's `setTags` clears and rewrites a key's tags as `user` — the user taking over, allowed.
- Backup exports `source`; restore uses `json.optString("source", "user")` so old backups become `user`.

### DAO and repository additions

In `CustomAttrsDao`:

- `getTagsBySource(source): Flow<List<CustomAttributeEntity>>`
- `getTagsBySourceForKeys(keys, source): Flow<List<CustomAttributeEntity>>`
- `getAllTaggedKeys(): Flow<List<String>>` (`SELECT DISTINCT key ... type='tag'`) — also used by plan 05.
- `addTagIfAbsent(key, tag, source)`: `INSERT ... SELECT ... WHERE NOT EXISTS (SELECT 1 ... key=:key AND type='tag' AND value=:tag)`.
- `replaceTags(key, tags, source)` (`@Transaction`): delete the key's `type='tag'` rows, insert the list. Used only by the confirmed replace path.
- `deleteTagsBySource(source)` for "Remove all AI tags".

In `SavableSearchableRepository`: `suspend fun insertIfAbsent(searchable: SavableSearchable)` using `SearchableDao.insert` (`IGNORE`; never resets visibility or favorites). The writer awaits it before the first tag write.

No `ai_attempt` or `ai_suggestion` rows. AI tag rows (`source='ai'`) are the record of what has been tagged.

## Candidate matrix

`U` = user tags on the app, `A` = AI tags, `maxTags` caps AI-added tags.

| App state | composite off | composite on |
|---|---|---|
| `U=0, A=0` (untagged) | eligible | eligible |
| `U=0, A>0, A<maxTags` | skip | eligible, add |
| `U=0, A>0, A>=maxTags` | skip | skip |
| `U>0`, `protect=true` | **skip** | eligible, add |
| `U>0`, `protect=false` | eligible, **replace** | eligible, add |

Rules:

- Overwrite is allowed **only** when `protectManualTags=false` and `compositeTags=false`.
- Composite always wins over overwrite: it adds, never deletes.
- Default (`protect=true`, `composite=false`) only touches untagged apps.
- Hidden apps (`hiddenKeys`), non-primary users, and `isPrivate` apps are excluded before the matrix.
- If no tags exist globally and `allowNewTags=false`, there is no legal output: the dialog shows "No tags exist. Enable Allow new tags to let the AI create them" with a one-tap enable. No request is made.

## Tag resolution (existing tags win)

Pure function in `data:aitags`, applied to every model-returned tag:

1. Normalize: trim, collapse whitespace, reject control characters, length 2..32.
2. Case-insensitive lookup in the canonical tag list → use the **existing spelling**.
3. No match and `allowNewTags=false` → drop.
4. No match and `allowNewTags=true` → accept only if not a normalized duplicate of an existing tag or one created earlier in the run, and not in `other`, `uncategorized`, `unknown`, `misc`. Add to the canonical list immediately so later apps reuse it.
5. Drop tags the app already has (any source, case-insensitive).
6. Dedupe; truncate to `maxTags`.
7. At most 10 new tags per run; after the cap, only existing tags are accepted.

The prompt says "prefer existing tags", but the resolver is the authority.

## Preflight

`probe()` sends no app data:

1. `GET {baseUrl}/models` with `Authorization: Bearer` when a key is set. 2xx → success (return model ids for the picker). 401/403 → auth error. 404/405/501 → fall through.
2. `POST {baseUrl}/chat/completions` with `model`, one user message `ping`, `max_tokens=1`, `temperature=0`. 2xx → success. 400 model-not-found → model error. 401/403 → auth error.

Fingerprint `SHA-256(baseUrl|model|apiKey|allowInsecureTls)` is stored on success with `aiTaggingValidatedAt`; any config change clears it. Running requires a fingerprint match. The probe runs at the start of every run. Response bodies and the key are never logged.

### Slow backends and timeouts

- The client installs Ktor `HttpTimeout`: `connectTimeoutMillis = 15_000`, `socketTimeoutMillis = requestTimeout`, `requestTimeoutMillis = requestTimeout`. Ktor's default is no request timeout, which is unacceptable for a local model that can take minutes.
- `requestTimeout` comes from `aiTaggingRequestTimeoutSeconds` (default 180 s). On timeout the run reports "backend timed out" and stops; the user can raise the timeout and press Run again. No automatic retry.
- The progress dialog shows a "Waiting for model (up to N s)…" state during each call, so a slow backend does not look frozen.
- Batch size comes from `aiTaggingBatchSize` (default 20). A slow backend needs fewer apps per call; a fast one can use 50.
- Cancellation cancels the in-flight Ktor call through coroutine cancellation.

## Manual run and progress

- `AiTaggingRunner` is a suspend orchestrator (repository scope, not ViewModel scope) exposing `preview()` and `run(onProgress)`.
- `preview()` is network-free and returns: eligible count, replace count (when overwrite is active), untagged count, skipped count.
- The settings screen's Run button opens a dialog:
  - **Check**: probe; on failure show the error and do not start.
  - **Summary**: "Will process N of M apps." If replace mode: "This replaces manual tags on K apps." If no tags and new tags disallowed: the one-tap enable hint.
  - **Progress**: `Processed p / N`, `Tagged x`, current app label, Cancel. Cancel is cooperative; already-written tags stay.
  - **Done**: tagged / no-match / error counts. Closing and reopening re-attaches to a run still in progress.
- On completion, store `aiTaggingLastRunAt`, `aiTaggingLastRunTagged`, `aiTaggingLastRunTotal`.
- The Tags settings screen's "Run AI categorization" navigates to this screen if unconfigured, otherwise opens the same dialog.

## Run algorithm

1. Read settings. If disabled → no-op.
2. Fingerprint mismatch → status `NeedsValidation`, no network.
3. Build the candidate list from `AppRepository.findMany()` minus hidden keys, non-primary users, and `isPrivate` apps, then apply the matrix.
4. If zero candidates → no network, show "nothing to do".
5. Probe (no app data). Failure → stop.
6. Batch by `aiTaggingBatchSize` (default 20). For each app: build the payload (label, package, optional store URL), call the model, parse, resolve, write.
7. Write:
   - Add mode: `insertIfAbsent(app)` then `addTagIfAbsent(key, tag, "ai")`. Never delete.
   - Replace mode (`protect=false`, `composite=false`, `U>0`): `insertIfAbsent(app)` then `replaceTags(key, resolved, "ai")` **only if `resolved` is non-empty**. An empty model answer leaves the app untouched.
8. Errors: 401/403/400 → stop and report; 429/5xx/network → stop and report. No `Result.retry()`, no backoff loops. Already-applied tags stay.
9. Cancellation: `ensureActive()` per batch and before each write.

Each call uses `aiTaggingRequestTimeoutSeconds` (default 180 s). A timeout stops the run and is reported. Log counts only; never app lists, prompts, responses, or keys.

## On-install trigger

- Manifest receiver `AiTaggingInstallReceiver` in `data:aitags/src/main/AndroidManifest.xml`:
  - `ACTION_PACKAGE_ADDED` with `<data android:scheme="package"/>`.
  - Ignore `EXTRA_REPLACING=true` (updates are not new apps).
  - `android:exported="false"` — the system is allowed to deliver; third-party apps cannot spoof the protected broadcast.
- The receiver enqueues a unique one-shot `AiTaggingInstallWorker` (`ExistingWorkPolicy.KEEP`, `setInitialDelay(aiTaggingInstallDelaySeconds)`, no input data). It does not read settings or touch the network. The default delay is 120 s; the UI offers 1 / 5 / 15 min. A longer delay covers slow package-manager and launcher-cache updates.
- The worker:
  1. Reads settings; if disabled or fingerprint invalid → success, no network.
  2. Finds installed apps (primary user, deduped by package) whose `PackageInfo.firstInstallTime` is later than `aiTaggingLastInstallScanAt`. Do not use a fixed "last N minutes" window: a 15-minute delay would miss apps installed just before the worker starts.
  3. On a successful scan, update `aiTaggingLastInstallScanAt = now`; on failure leave it, so the next install scan includes the app again.
  4. Applies the candidate matrix. If none are eligible → success, no network.
  5. Runs the same probe + batch path as a manual run, capped to one batch (`aiTaggingBatchSize`). Extra apps stay for the next install or a manual run; this keeps the worker inside WorkManager's 10-minute execution limit even with a 300 s request timeout.
  6. Any failure → `Result.success()` with a log; no retry. The next manual run catches the app.
- Enabling the feature sets `aiTaggingLastInstallScanAt = now`, so apps installed before opt-in are not swept up.
- Cost: one WorkManager wake (negligible), one probe (`/models` is free; the 1-token ping is negligible), and one chat call per install burst. With a local Ollama endpoint the marginal cost is zero; with a hosted provider it is a few hundred tokens per install. `aiTaggingRunOnInstall` defaults true; the UI says "Every new app install sends one request. Disable for metered APIs."

## UI

New `AiTaggingSettingsRoute` / `AiTaggingSettingsScreen` (+ VM) in `app/ui/.../settings/ai/`, registered in `SettingsActivity.kt`, linked from `SearchSettingsScreen.kt` next to Tags.

Fields:

- Enable switch (disabled until a fingerprint match).
- Base URL (empty default), model, masked API key with "optional for local endpoints".
- **Test connection** button: runs `probe()` with the current fields, shows a spinner while waiting (up to the configured timeout), then a result: success and the model list (tap one to select it), auth error, model not found, TLS error, timeout, or network error. On success it stores the validation fingerprint and enables the Enable switch. A failed test never blocks saving the fields. The test sends no app data.
- Allow new tags (default off).
- Protect manual tags (default on): "Skip apps that already have manual tags."
- Composite tags (default off): "Add AI tags even when an app already has tags. Never removes them."
- Max AI tags 1/2/3/5.
- Include store link.
- Request timeout 60 / 120 / 180 / 300 s (default 180), with "Use a higher value for a slow local model."
- Apps per request 10 / 20 / 50 (default 20).
- Run on install (default on) with the cost note.
- Install delay 1 / 2 / 5 / 15 min (default 2 min), with "How long to wait after an install before tagging."
- Allow insecure TLS with the full warning: "Disables certificate and hostname checks for every request this feature makes. Anyone on the network path can read and modify the traffic. Use only for a backend you control."
- Run button + progress dialog per Manual run and progress.
- Last run summary.
- "Remove all AI tags" (`deleteTagsBySource("ai")`); manual tags remain.

Warning near Protect/Composite: when `protect=false` and `composite=false`, "Runs replace all tags on affected apps, including manual tags."

English strings only in `core/i18n/.../strings.xml`.

## Verification

All Gradle commands are **user-run**; the agent records the output.

- Full build: `.\gradlew.bat assembleDefaultDebug`
- Full tests: `.\gradlew.bat test`
- Per module: `.\gradlew.bat :data:database:assembleDebug`, `.\gradlew.bat :core:preferences:testDebugUnitTest`, `.\gradlew.bat :data:aitags:testDebugUnitTest`, `.\gradlew.bat :app:ui:assembleDebug`.
- Manual:
  1. Disabled → Run absent; no network.
  2. Self-signed endpoint, TLS off → certificate error, no app data. TLS on → probe succeeds.
  3. Test connection: wrong key → auth error; unknown model → model-not-found; valid config → success and model list; no app data in any case.
  4. Slow backend: set timeout 60 s against a backend that takes 90 s → timeout error, no retry; raise to 300 s → succeeds. The dialog shows "Waiting for model" instead of freezing.
  5. Zero tags + new tags off → hint, no request; one-tap enable → run proceeds.
  6. Defaults (`protect=true`, `composite=false`) → only untagged apps are sent; manually tagged apps are untouched.
  7. `composite=true` → AI adds alongside an app's manual tags; manual tags remain; re-running does not duplicate.
  8. `protect=false`, `composite=false` → dialog warns and shows the replace count; run replaces tags only when the model returns tags; empty answer leaves the app untouched.
  9. Progress shows `Processed p/N` and `Tagged x`; Cancel stops; already-written tags remain.
  10. Network killed after the probe → run stops; no automatic retry; Run again works.
  11. On-install on, delay 1 min: install an APK → one worker after the delay, one request; update the same APK → no request; on-install off → no request. Set the delay to 5 min and confirm the worker waits.
  12. "Remove all AI tags" → only `source='ai'` rows go; manual tags stay.
  13. AI-tagged app never launched/favorited appears under its tag and survives Debug cleanup.
  14. Backup export → no API key, `source` present.
- Migration: upgrade from schema 7 / DB 34; tags survive with `source='user'`; app starts.

## Implementation Status (2026-12-04)

All tasks T1–T11 are implemented in the working tree. **No Gradle command has been run from the
agent session**, so every checkbox below stays open until the user-run verification passes.

Static review covered: imports and resource references, Room entity/DAO/migration consistency, the
Koin graph, settings schema fields, and every new string.

Implementation deviations from the task text:

- `AiTaggingSettings` clears the validation fingerprint only for the four fields that are part of it
  (base URL, model, API key, insecure TLS). Clearing it for `maxTags` or a timeout would disable the
  Enable switch after a harmless change. A change to any of those four also turns the feature off, so
  "enabled" always implies "validated".
- The validation fingerprint is a SHA-256 over base URL, model, insecure TLS **and a random
  credential id**, not the API key. The fingerprint is written to the cleartext `settings.json` and
  exported by the in-app backup, so it must not be brute-forceable against a weak key. The credential
  id lives in the encrypted prefs next to the key and rotates whenever the key is set.
- The install scan records the time the scan started, not the time it finished, so an app installed
  during a long run is picked up by the next scan instead of being skipped.
- `getTagsBySourceForKeys` was dropped; `getTagsBySource` plus in-memory grouping covers the runner
  and has no second caller.
- `data:aitags` depends on `ktor-client-core` and `ktor-client-okhttp` only. Bodies are decoded with
  kotlinx.serialization directly, so ContentNegotiation and the rest of the Ktor bundle are not
  needed. It also drops `:core:crashreporter`, `:core:ktx` and `:data:customattrs`: the runner uses
  `CustomAttrsDao` directly and logs failures without a crash report.
- `AiTaggingInstallReceiver` reads the install delay with `goAsync()` and a 2 s cap, falling back to
  120 s, so a slow DataStore read cannot approach the receiver's ANR budget.
- The Tags screen entry opens the AI screen with the run dialog already open
  (`AiTaggingSettingsRoute(openRunDialog = true)`).
- `35.json` is not committed: it is generated by the next build and the agent cannot run Gradle.
  Commit it after the first successful `:data:database` build.
- Local endpoints are gated by Android 17's local-network permission. The runner and the Test
  connection button refuse a private address without `ACCESS_LOCAL_NETWORK` and return a typed
  failure; the settings screen detects a private host and offers a one-tap grant. Without this the
  OS drops the TCP connection and it looks like the generic timeout that this task originally
  produced.
- New unit tests cover the matrix (`CandidateSelectorTest`), the resolver (`TagResolverTest`), the
  parser (`ResponseParserTest`), the connection fingerprint (`AiTaggingConnectionTest`) and local
  host detection (`LocalNetworkTest`). TLS, timeout and on-install behavior remain manual checks.

## Tasks

- [ ] **T1: Tag provenance (DB 34 → 35)** — Add `source` + `CustomAttributeSource`; `Migration_34_35`; bump `AppDatabase` to 35; export/restore `source` in `CustomAttributesRepository`; commit `35.json`.
  - Depends on: none
  - Verify (user): `.\gradlew.bat :data:database:assembleDebug`; upgrade test.

- [ ] **T2: Settings schema 8** — Add the fields from Settings; bump `schemaVersion` 7 → 8; add `Migration8` (no-op) and register it.
  - Depends on: none (parallel with T1)
  - Verify (user): `.\gradlew.bat :core:preferences:testDebugUnitTest`.

- [ ] **T3: `AiTaggingSettings` + `AiSecrets`** — Data class + flows + setters (clear fingerprint on change); `EncryptedSharedPreferences` for the key; add the backup excludes.
  - Depends on: T2
  - Verify (static): fields match T2; secrets are not `Backupable`; both XMLs exclude `ai_secrets.xml`.

- [ ] **T4: `data:aitags` module + wiring** — `settings.gradle.kts`; `build.gradle.kts` with kotlin, WorkManager, Ktor bundle, Koin, securitycrypto, serialization plugin, `testImplementation(libs.bundles.tests)`; project deps `:core:base`, `:core:preferences`, `:core:crashreporter`, `:core:ktx`, `:data:database`, `:data:customattrs`, `:data:applications`, `:data:searchable`. Register `aiTagsModule`; add the module to `app:app` and `app:ui`. Do not depend on `:services:tags`.
  - Depends on: T3
  - Verify (user): `.\gradlew.bat :data:aitags:assembleDebug`.

- [ ] **T5: Candidate matrix + DAO/repository** — Add the DAO methods, `getAllTaggedKeys`, `insertIfAbsent`, `replaceTags`, `deleteTagsBySource`; implement `AiTaggingRepository.preview()` and the matrix. No network.
  - Depends on: T1, T4
  - Verify: unit tests for the matrix with fakes.

- [ ] **T6: API client + preflight + TLS** — `ChatCompletionsApi`: DTOs, bearer header, `Json.Lenient`, `HttpTimeout` (15 s connect, configurable request/socket timeout), `response_format` with one fallback retry without it, structured errors (including `Timeout`). `probe()` exactly as specified. Stock and trust-all clients. Never log bodies or keys.
  - Depends on: T4
  - Verify (user): `.\gradlew.bat :data:aitags:assembleDebug`; TLS and timeout tests 2 and 4.

- [ ] **T7: Resolver + parser** — Pure `TagResolver` and `ResponseParser` (strip code fences, map package → all keys with that package, ignore unknown packages). Tests: canonicalization, case-insensitive match, drop invented, new-tag cap, stoplist, dedupe, maxTags, old-backup source default.
  - Depends on: T4
  - Verify (user): `.\gradlew.bat :data:aitags:testDebugUnitTest`.

- [ ] **T8: Runner + progress + cancellation** — `AiTaggingRunner` with `preview()` and `run(onProgress)`, batches from `aiTaggingBatchSize`, configurable timeout, add/replace paths, no retries, cooperative cancel, last-run persistence, counts-only logging. Progress includes a `waitingForModel` phase.
  - Depends on: T5, T6, T7
  - Verify: static + manual 4–10.

- [ ] **T9: On-install receiver + worker** — Manifest receiver (`PACKAGE_ADDED`, skip replacing, `exported=false`), unique one-shot with `aiTaggingInstallDelaySeconds`, scan `firstInstallTime > aiTaggingLastInstallScanAt`, update the marker on success, matrix filter, same runner, one batch max, failures return success (no retry). Enabling sets the scan marker to now.
  - Depends on: T8
  - Verify: manual 11.

- [ ] **T10: Settings UI + run dialog** — Route/screen/VM, fields, warnings, Test connection button (spinner, result, model list, stores fingerprint), timeout/batch/install-delay dropdowns, Run dialog with summary/progress/cancel/results, last-run summary, "Remove all AI tags"; Tags screen entry.
  - Depends on: T8
  - Verify (user): `.\gradlew.bat :app:ui:assembleDebug`; manual 1–10, 12.

- [ ] **T11: Docs** — `docs/docs/user-guide/concepts/ai-tagging.md`; link from `tags.md` and `sidebar.ts`. Cover opt-in, exactly what leaves the device, preflight, manual/on-install triggers and cost, existing-tag priority, protect/composite/overwrite matrix, no-tags behavior, TLS warning, remove-AI-tags, provider examples (OpenAI, Ollama, LM Studio, OpenRouter).
  - Depends on: T10
  - Verify (user): `npm run docs:build` from `docs/`.

## Decisions Log

- 2026-08-15: OpenAI-compatible only; label + package always; store link optional; visible primary-profile apps only. — User Q6/Q7/Q13.
- 2026-12-04: **Protect toggle restored.** `protectManualTags=true` skips apps with manual tags when composite is off; `false` allows replacement. — User.
- 2026-12-04: **Composite toggle added.** `compositeTags=true` may add AI tags to already-tagged apps; it never deletes. Composite wins over overwrite. — User.
- 2026-12-04: **Overwrite only when `protect=false` and `composite=false`**, with a counted confirmation and an empty-answer guard. — User accepted precedence table.
- 2026-12-04: **Manual-only runs plus on-install.** No periodic schedule, no retries, no attempt ledger, no staged mode. Progress dialog with `x/N` and cancel. — User.
- 2026-12-04: **On-install is a manifest receiver + one-shot worker**, with a configurable delay (default 120 s) and a `lastInstallScanAt` marker; default on, with a cost note. — User asked for cost; proposal.
- 2026-12-04: **Assume a slow backend.** Request timeout is configurable (default 180 s), batches default to 20, and the dialog shows a "waiting for model" phase. — User.
- 2026-12-04: **Test connection button** in the LLM config: sends no app data, shows a spinner, returns the model list on success, and stores the validation fingerprint. — User.
- 2026-12-04: **Zero tags + `allowNewTags=false` stays gated**, with a one-tap enable in the dialog. — User chose "keep the gate".
- 2026-12-04: API key in Keystore-encrypted prefs, excluded from backup. — Security.
- 2026-12-04: Settings schema 7 → 8; DB 34 → 35. — Repo state.

## Blockers

- none. (Gradle verification is user-run by policy.)

## Handoff Notes

- Draft rewritten 2026-12-04 against the current repo: settings schema 7, DB 34, WorkManager 2.12.0, Koin 4.2.2, Ktor 3.6.1.
- Order: T1/T2 → T3 → T4 → T5/T6/T7 → T8 → T9/T10 → T11.
- No Gradle from the agent; hand commands to the user.
- Re-grep before editing; symbols were verified at draft time, line numbers omitted deliberately.
