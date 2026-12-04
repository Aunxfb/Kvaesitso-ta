# 2026-12-04 — upstream sync, submodule removal, gate supersede

## Done

- `12d30cf12` merged `upstream/main` (`2f375b174`, 155 commits). Three conflicts, all adjacent
  additions, resolved by keeping both sides (`D001`).
- `f9d4cfa0d` removed the `HowToAI` submodule and repointed `AGENTS.md` at `global-refs` (`D005`).
- `c75eb0c1b` added `SavableSearchable.isOsAppLockEnabled()` and wired it into the three launch
  chokepoints (`D002`, `D003`).
- `900ac7d62` hid the per-app auth switch when the OS lock is enabled, with a hint string when the
  OS supports locking but has it off.
- `ffc1f1fa1` added `.github/workflows/sync-upstream.yml` (`D004`).
- `b7711d229` merged upstream's `025352697` (Italian translation).
- `AGENTS.md` version facts refreshed: AGP 9.4.1, Kotlin 2.4.21, Gradle 9.6.0, `targetSdk=37`.
- Plans: `plans/ToDo/03-upstream-sync-and-supersede.md`, `plans/ToDo/04-weekly-upstream-sync.md`.

## Open

- **`b7711d229` is unpushed.** `origin/main` is still `ffc1f1fa1`. If it stays local, Monday's sync
  merges `025352697` again and pushes a second merge commit. Harmless, permanently confusing.
- **Nothing has been compiled.** Not the merge, not `services/authgate`, not the supersede logic.
  Plan 03's T5 and plan 04's static claims are unverified until a build runs.
- **The `AGENTS.md` policy edit is unapplied** — the proposed `## Upstream sync` section, the `gh`
  absence, the PowerShell stderr trap, and the correction to the services-depends-on-`core:base`
  rule, which eight service modules already violate.
- `plans/ToDo/01-biometric-gating.md` is still marked `in_progress` although the feature shipped
  months ago.

## Next command

```
.\gradlew.bat assembleDefaultRelease
```

A green run closes plan 03 T5. If it fails, suspect the Kotlin 2.3 → 2.4 bump in
`services/authgate`.

## Traps

- **Gradle from an agent shell hangs indefinitely.** Never run `.\gradlew.bat`, not even `tasks`.
  Hand the command to the user.
- `assembleDefaultNightly` cannot run locally: its signing config resolves
  `${System.getenv("RUNNER_TEMP")}/keystore/keystore.jks`.
- `gh` is not installed locally. CI status and `workflow_dispatch` are browser-only.
- PowerShell surfaces git's stderr as `NativeCommandError` with exit code 1, even on a successful
  push. Verify with `git rev-parse HEAD` against `git rev-parse origin/main`.
- Workflow YAML must stay LF in the blob (`git ls-files --eol <file>`). CRLF breaks the bash
  heredocs in a `run:` block on the runner.
- Upstream's app lock is Android **17.2**, not 17. The test device runs 17.0, so the supersede path
  cannot be exercised there.
