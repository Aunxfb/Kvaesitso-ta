# 2026-12-04 — AI auto-categorization implemented (plan 02)

## Done

- Implemented all tasks T1–T11 of `plans/ToDo/02-ai-auto-categorization.md`:
  - DB 34 → 35: `CustomAttributeEntity.source` + `CustomAttributeSource` + `Migration_34_35`;
    backup export/restore carries `source`.
  - Settings schema 7 → 8 with 19 `aiTagging*` fields and `Migration8`.
  - `AiTaggingSettings` (`core:preferences`) and `AiSecrets` (Keystore-backed, excluded from both
    backup XMLs).
  - New `data:aitags` module: HTTP client, probe, resolver, parser, prompt builder, candidate
    matrix, runner, repository, install receiver/worker, Koin module.
  - `SavableSearchableRepository.insertIfAbsent`.
  - Settings UI (`app/ui/.../settings/ai/`), route registration, entries in Search and Tags.
  - Docs page `docs/docs/user-guide/concepts/ai-tagging.md`, sidebar link, tags.md link.
- Local commit only; **not pushed** (push needs the user's word).
- Real compiler checks that the agent *can* run without Gradle:
  - Compiled `TagResolver`, `ResponseParser`, `AiTaggingFailure`, `AiTaggingConnection`,
    `ChatCompletionsClient`, `AiTaggingProbe`, `PromptBuilder` with `kotlin-compiler-embeddable`
    2.4.21 against Ktor 3.6.1 + kotlinx.serialization 1.12 + `core:shared` classes.jar: clean.
  - Ran resolver/parser behavior checks (case-insensitive match, invented-tag drop, new-tag cap,
    stoplist, dedupe, maxTags, normalization, code fences, invalid shapes): all passed.

## Security
- The API key is in `ai_secrets.xml` (Keystore-backed `EncryptedSharedPreferences`), never in
  `settings.json`, never in either backup rule file, never in the in-app backup (which is an
  allow-list of `Backupable`), and never logged.
- `AiTaggingConnection.toString()` redacts the key.
- The persisted validation fingerprint first hashed the API key, which put a key-derived digest in
  the cleartext `settings.json` and in the in-app backup. Fixed before shipping: the fingerprint now
  hashes a random credential id stored beside the key, rotated on every key change. Verified by
  `AiTaggingConnectionTest`.

## Open

- Every Gradle verification is still user-run. The plan's checkboxes stay open deliberately.
- `35.json` is not committed; the first `:data:database` build generates it.
- `:data:aitags` was **not** fully compiled: the Android/WorkManager files (runner, repository,
  secrets, receiver, worker, module) had no classpath available outside Gradle.
- Compose screens were statically reviewed only.

## Next command

```
.\gradlew.bat :data:aitags:testDebugUnitTest :app:ui:assembleDebug
```

Then `.\gradlew.bat assembleDefaultDebug`. On success, tick the plan tasks and commit the generated
`35.json`.

## Traps

- **Android 17 blocks local-network TCP unless `ACCESS_LOCAL_NETWORK` is granted, and it looks like a
  timeout.** targetSdk 37 apps get no prompt and no distinct error; the socket just never connects.
  The manifest declares the permission and the Nextcloud/Owncloud login flows request it; the AI
  tagging screen must do the same. Detect private hosts with `isLocalNetworkHost()`.
- **Gradle from an agent shell hangs.** Still true. Never run `.\gradlew.bat`.
- **Kotlin 2.4.21 crashes compiling a `data object` whose supertype is an exception**
  (`Exception while generating code for toString ... returnType=kotlin.Nothing`). Use plain `object`
  for exceptions. `data object` in a sealed interface is fine. Reproduced with a 6-line file.
- Ktor's OkHttp engine in 3.6.1 resolves OkHttp **5.5.1**, where
  `sslSocketFactory(SSLSocketFactory)` is `DeprecationLevel.ERROR`; the 2-arg overload with an
  `X509TrustManager` is the one that compiles.
- `android:exported="false"` on a manifest receiver still receives broadcasts sent by the system
  (per the `<receiver>` docs), so PACKAGE_ADDED works while third-party apps cannot spoof it.
- Compiler-embeddable can be driven directly from the Gradle cache for cheap syntax/type checks;
  it needs `kotlin-stdlib`, `annotations` and `kotlinx-coroutines` on its own classpath, plus
  `-Xplugin=<kotlin-serialization-compiler-plugin-embeddable>` for `@Serializable`.
