# 2026-12-04 — authgate settings screen compile failure

## Done

- Diagnosed `:app:ui:compileReleaseKotlin` failure: `COMPOSABLE_INVOCATION` at
  `AuthGateSettingsScreen.kt:145`. `LocalDensity.current` is a `@Composable` getter and was read
  inside the non-composable calculation lambda of `remember(app.key) { ... }`.
- Fixed by hoisting `val density = LocalDensity.current` into the composable body (line 51, beside
  `LocalContext.current`) and using `with(density) { 32.dp.roundToPx() }` inside the lambda.
  Also added `density` to the `remember` keys, so a runtime density change re-fetches the icon at
  the right pixel size. `HiddenItemsSettingsScreen.kt` omits that key; the extra key is deliberate,
  not drift to be "fixed" back.
- User ran `.\gradlew.bat :app:ui:compileReleaseKotlin`: **BUILD SUCCESSFUL in 3m 19s**.

## Open

- The green `:app:ui:compileReleaseKotlin` supersedes part of the "nothing has been compiled"
  note in `2026-12-04-upstream-sync.md`: `app:ui` release Kotlin now provably compiles, which
  covers the merged upstream work that lands there (including the authgate OS-lock changes).
  Nothing else is verified. `services/authgate` and the full `assembleDefaultRelease` are still
  uncompiled.
- No plan file was written for this fix and none is needed; it was a one-line change.

## Next command

```
.\gradlew.bat assembleDefaultRelease
```

Still the outstanding verification from `2026-12-04-upstream-sync.md`. If it fails outside
`app:ui`, suspect the Kotlin 2.3 → 2.4 bump in `services/authgate`, not this fix.

## Traps

- **Gradle from an agent shell hangs indefinitely.** Never run `.\gradlew.bat`, not even `tasks`.
  Hand the command to the user. Restated because it is the trap that costs the most time.
- Compose: a `CompositionLocal` read (`LocalDensity.current`, `LocalContext.current`, the
  `LocalXxx.current` family) cannot appear inside `remember`, `derivedStateOf`, `LaunchedEffect`,
  or any other non-composable calculation lambda. Hoist it into the composable body. The
  near-identical sibling screen to copy is `HiddenItemsSettingsScreen.kt:58`.
- The compiler reports the offending call at the `with(...)` column, not at the `remember` that
  made it illegal. Read one level up.
