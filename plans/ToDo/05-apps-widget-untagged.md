---
title: Apps Widget "Untagged" Tag
status: draft
last_updated: 2026-12-04
harness: plain
---

# Apps Widget "Untagged" Tag

## Goal

Add an "Untagged" chip to the Apps widget's tag selector. Selecting it lists every installed app that has no tag assigned (manual or AI). The chip is shown by default and can be turned off in the widget configuration.

This is independent of `plans/ToDo/02-ai-auto-categorization.md`. It ships without the AI feature. If the AI feature ships, AI tags are ordinary `type='tag'` rows and keep a tagged app out of this list automatically.

## Non-Goals

- No change to the app drawer or search app list; widget only.
- No change to tag assignment, tag editing, or tag persistence.
- No new database table or column; no Room migration.
- No per-profile UI. Work-profile apps follow `AppRepository.findMany()`; private-space apps are excluded.
- No changes to the AI feature itself.

## Invariants

1. **"Untagged" means no `type='tag'` row for that key**, regardless of `source` (`user` or `ai`).
2. **Hidden apps never appear.** Hidden means `Searchable.visibility = Hidden` (value 2). Search-only apps are not hidden and do appear.
3. **The sentinel never reaches the database.** The chip's selection value is an in-memory constant, intercepted before any tag query.
4. **No hard-coded UI text.** All labels go to `core/i18n/src/main/res/values/strings.xml`; never edit `values-*`.

## Context and References

Verified against the repo on 2026-12-04.

- Widget model: `data/widgets/.../AppsWidget.kt` — `AppsWidget` (`Type = "favorites"`) and `FavoritesWidgetConfig` (`customTags`, `tagList`, `editButton`, `compactTags`, `tagsMultiline`, `skipRows`). Config is serialized JSON on `PartialWidgetEntity`; new fields with defaults keep old widgets working.
- Widget VM: `app/ui/.../launcher/widgets/favorites/AppsWidgetVM.kt` — extends `FavoritesVM`, overrides `favorites`, applies `skipRows`.
- Base VM: `app/ui/.../ui/common/FavoritesVM.kt` — `selectedTag: MutableStateFlow<String?>`, `customAttributesRepository.getItemsForTag(tag)` for real tags. Its `customAttributesRepository` is `private` today and is created per injection (`factory`); widen it to `protected` so the widget subclass reuses the same instance instead of injecting a second one.
- Widget UI: `app/ui/.../launcher/widgets/favorites/AppsWidget.kt` — builds `Tag(it)` from `config.tagList` or `pinnedTags`, passes them to `FavoritesTagSelector`.
- Selector: `app/ui/.../ui/common/FavoritesTagSelector.kt` — `TagChip` loop, `showFavorites`, long-press opens `showEditTagSheet(tag.tag)`.
- Chip: `app/ui/.../ui/common/TagChip.kt` — renders `tag.tag` (ignores `Tag.labelOverride`, which exists on `Tag`).
- Tag model: `core/base/.../search/Tag.kt` — `data class Tag(val tag: String, override val labelOverride: String? = null)`.
- App source: `data/applications/.../AppRepository.kt` — `findMany(): Flow<ImmutableList<Application>>` returns all installed apps from `LauncherApps`. The `Searchable` table is **sparse** (only saved/favorited/customized items), so it is not an app list.
- Apps are `Application` (`core/base/.../search/Application.kt`): `key`, `user`, `isPrivate` (`LockedPrivateProfileApp.isPrivate = true`).
- Hidden keys: `data/searchable/.../SavableSearchableRepository.kt` — `getKeys(minVisibility = Hidden, maxVisibility = Hidden)`. The DAO compares `hidden <= :minVisibility AND hidden >= :maxVisibility`, so **both bounds are required** to select hidden-only rows. `maxVisibility = Default` alone returns the full range.
- Tagged keys: `data/database/.../CustomAttrsDao.kt` — add `SELECT DISTINCT key FROM CustomAttributes WHERE type = 'tag'`. The repository `data/customattrs/.../CustomAttributesRepository.kt` owns the `AppDatabase` and the `SavableSearchableRepository`.
- Config UI: `app/ui/.../ui/launcher/sheets/ConfigureWidgetSheet.kt` — `ConfigureFavoritesWidget(widget, onWidgetUpdated)`; `SwitchPreference` is already imported there.
- Strings: `core/i18n/src/main/res/values/strings.xml`.
- Docs: `docs/docs/user-guide/widgets/favorites-widget.md`; sidebar already lists it in `docs/docs/user-guide/sidebar.ts`.
- Constraint: **the agent must not run Gradle.** Hand commands to the user and record the output.

## Behavior specification

### Chip and selection

- `AppsWidget.UntaggedTag = "\u0000untagged"` — a constant in the `AppsWidget` companion. The NUL prefix makes collision with a user-created tag impossible.
- `FavoritesWidgetConfig` gains `showUntaggedTag: Boolean = true`.
- `AppsWidget` builds `displayTags` as:
  - custom mode: `config.tagList.map { Tag(it) }`
  - default mode: `pinnedTags`
  - append `Tag(AppsWidget.UntaggedTag, labelOverride = stringResource(R.string.untagged))` when `showUntaggedTag` is true.
- The selector renders when `favoritesEditButton || (!customTags && pinnedTags.isNotEmpty()) || (customTags && tagList.size > 1) || showUntaggedTag`.
- Selecting the chip sets `selectedTag = UntaggedTag`. Tapping it again with `showFavorites` returns to `null`, same as real tags.
- Long-press on the chip does nothing (no edit-tag sheet). Implement by giving `FavoritesTagSelector` a `tagEditable: (Tag) -> Boolean = { true }` parameter and passing `{ it.tag != AppsWidget.UntaggedTag }`.
- `TagChip` renders `tag.labelOverride ?: tag.tag` so the chip shows the localized "Untagged" while the sentinel stays in `tag.tag`.

### Data

`AppRepository.findMany()` is the app source. No `Searchable.getKeys` app list.

```
taggedKeys = customAttributesRepository.getTaggedKeys()          // Flow<Set<String>>, type='tag'
hiddenKeys = searchableRepository.getKeys(
    minVisibility = VisibilityLevel.Hidden,
    maxVisibility = VisibilityLevel.Hidden,
)                                                                // Flow<List<String>>
untagged = combine(appRepository.findMany(), taggedKeys, hiddenKeys) { apps, tagged, hidden ->
    apps.filter { it.key !in tagged && it.key !in hidden && !it.isPrivate }
        .sortedBy { it }
}
```

- `AppRepository.findMany()` reacts to installs, removals, suspensions, and profile changes (LauncherApps callback).
- `getTaggedKeys()` reacts to tag changes, so tagging/untagging an app updates the list live.
- `hiddenKeys` reacts to visibility changes.
- Work-profile apps are included (they are part of `findMany()`); private-space apps are excluded via `isPrivate`.

### VM changes

- `AppsWidgetVM` injects `AppRepository` and `SavableSearchableRepository` (the base `FavoritesVM` already injects `CustomAttributesRepository`).
- Add `private val untagged` implementing the combine above.
- Replace the `favorites` override:

```kotlin
private val baseFavorites = selectedTag.flatMapLatest { tag ->
    if (tag == AppsWidget.UntaggedTag) untagged else super.favorites
}
override val favorites = baseFavorites.combine(skipSlots) { favs, skip -> ... }
```

  When the sentinel is selected, `super.favorites` is not collected, so no `getItemsForTag("\u0000untagged")` query runs.
- `updateWidget(widget)`: if `!widget.config.showUntaggedTag` and the current selection is `UntaggedTag`, reset to `null` before applying the custom-tag selection.

### Empty state

- When the sentinel is selected and the list is empty, show `R.string.favorites_empty_untagged` ("No untagged apps") with the tag icon. Real tags keep `favorites_empty_tag`.

### Configuration

- Add `SwitchPreference` to `ConfigureFavoritesWidget`: title `R.string.widget_config_untagged_tag`, summary `R.string.widget_config_untagged_tag_summary`, value `widget.config.showUntaggedTag`, `onValueChanged` updates the config.
- Default `true`, so existing widgets gain the chip; the switch turns it off.

## Verification

All Gradle commands are **user-run**. A task is not `done` until the user reports the result.

- Build: `.\gradlew.bat :app:ui:assembleDebug` → BUILD SUCCESSFUL.
- Manual, with at least one tag and several untagged apps:
  1. Add the Apps widget (or reconfigure an existing one). The "Untagged" chip is visible.
  2. Select it → all visible untagged apps are listed; tagged apps are absent.
  3. Tag an app from search → it disappears from the list without reopening settings.
  4. Remove that tag → it reappears.
  5. Hide an app (visibility Hidden) → it disappears. Search-only apps remain.
  6. Long-press the chip → no tag edit sheet.
  7. Turn the config switch off → the chip disappears; selection resets to Favorites.
  8. Create a user tag literally named "Untagged" → the chip and the user tag coexist (sentinel does not collide).
  9. If plan 02 is installed: run AI tagging on an app → it leaves the untagged list.
- Static: no edits under `values-*`; `FavoritesWidgetConfig` change is defaulted; `TagChip` label change only affects callers that pass `labelOverride` (none today).

## Tasks

- [ ] **T1: Tagged-keys query** — Add `getAllTaggedKeys(): Flow<List<String>>` to `data/database/.../CustomAttrsDao.kt` (`SELECT DISTINCT key FROM CustomAttributes WHERE type = 'tag'`). Add `getTaggedKeys(): Flow<Set<String>>` to `CustomAttributesRepository` (map to `toSet()`). If plan 02 already added `getAllTaggedKeys` (it lists the same method), keep one copy and skip the duplicate.
  - Depends on: none
  - Verify (user): `.\gradlew.bat :data:customattrs:assembleDebug` → BUILD SUCCESSFUL.

- [ ] **T2: Sentinel + VM** — Add `const val UntaggedTag = "\u0000untagged"` to `AppsWidget` companion. Add `showUntaggedTag: Boolean = true` to `FavoritesWidgetConfig`. In `FavoritesVM`, widen `customAttributesRepository` from `private` to `protected`. In `AppsWidgetVM`, inject `AppRepository` and `SavableSearchableRepository`, add the `untagged` combine, route the sentinel in `favorites`, and reset the selection in `updateWidget` when the chip is disabled.
  - Depends on: T1
  - Verify (static): sentinel is intercepted before `getItemsForTag`; `findMany()` is the app source; hidden query uses both bounds.

- [ ] **T3: Chip UI** — In `app/ui/.../favorites/AppsWidget.kt`, append the sentinel `Tag` (localized `labelOverride`) when `showUntaggedTag`, and include `showUntaggedTag` in the selector condition. In `FavoritesTagSelector.kt`, render long-press only for editable tags (`tagEditable` parameter) and pass `null` for the sentinel. In `TagChip.kt`, render `tag.labelOverride ?: tag.tag`.
  - Depends on: T2
  - Verify (user): `.\gradlew.bat :app:ui:assembleDebug` → BUILD SUCCESSFUL; manual steps 1, 2, 6, 8.

- [ ] **T4: Config switch + strings** — Add the `SwitchPreference` in `ConfigureFavoritesWidget`. Add `untagged`, `widget_config_untagged_tag`, `widget_config_untagged_tag_summary`, and `favorites_empty_untagged` to `core/i18n/src/main/res/values/strings.xml`. Use the untagged empty string in the widget empty state.
  - Depends on: T3
  - Verify (user): `.\gradlew.bat :app:ui:assembleDebug`; manual step 7.

- [ ] **T5: Docs** — Update `docs/docs/user-guide/widgets/favorites-widget.md` with the Untagged chip and the config switch. No sidebar change.
  - Depends on: T4
  - Verify (user): `npm run docs:build` from `docs/` → success.

## Decisions Log

- 2026-12-04: "Untagged" is a chip in the Apps widget, not a persisted tag. — Avoids polluting the tag namespace and the DB.
- 2026-12-04: Sentinel `"\u0000untagged"`, intercepted in the VM. — Cannot collide with user tags, never reaches the database.
- 2026-12-04: Show by default, configurable off. — User request; the switch avoids forcing the chip on users who do not want it.
- 2026-12-04: Apps come from `AppRepository.findMany()`, not `Searchable.getKeys`. — The `Searchable` table is sparse and would miss most installed apps.
- 2026-12-04: Hidden apps excluded; SearchOnly included; private-space excluded; work-profile included. — Matches the widget's existing visibility behavior and avoids leaking private-space apps.

## Blockers

- none. (Gradle verification is user-run by policy.)

## Handoff Notes

- Independent of plan 02. Can be implemented first; plan 02 does not touch these files.
- The only shared surface is `CustomAttrsDao` / `CustomAttributesRepository` (`getTaggedKeys()`), which is additive and does not affect existing tag flows.
- Re-grep paths before editing; symbols were verified at draft time.
- Do not use `SavableSearchableRepository.getKeys(...)` as the app list; it is the saved-items table, not installed apps.
