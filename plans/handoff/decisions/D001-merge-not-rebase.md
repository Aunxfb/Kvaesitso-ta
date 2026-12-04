# D001: Merge upstream, never rebase

Date: 2026-12-04
Status: accepted

## Decision
Sync `upstream/main` into `main` with merge commits (`--no-ff`), never rebase, never force-push.

## Reason
A merge needs no force-push, so an unattended workflow can perform it. Rebase produces a prettier
linear log but requires force-pushing `origin/main` on every sync, which no bot should be trusted
with and which would need approval each time.

## Consequences
- `git log` shows one merge bubble per sync. That is expected, not a mistake.
- Conflicts recur in the same files: `SearchableItemVM.kt`, `SettingsActivity.kt`,
  `gradle/libs.versions.toml`. All are adjacent additions: keep both sides, take upstream's
  `navigation3`/`work` pins, keep `androidx-biometric`.
- Never resolve a merge by `-X ours`, `--force`, or by dropping fork commits.
