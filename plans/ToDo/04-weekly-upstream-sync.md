---
title: Weekly automated upstream sync with an issue on conflict
status: in_progress
last_updated: 2026-12-04
harness: plain
---

# Weekly automated upstream sync

## Goal

Stop hand-merging upstream. A scheduled GitHub Actions job in the fork:

1. Fetches `MM2-0/Kvaesitso@main`.
2. Merges it into `main` when the merge is clean, and pushes the merge commit.
3. Opens a GitHub issue listing the conflicting files when the merge is not clean, and pushes nothing.
4. Re-checks every week and closes that issue automatically once a sync succeeds.

## Non-Goals

- No automatic conflict resolution. A bot resolving a semantic conflict is how you get a silently
  broken launcher.
- No pull-request flow. That was the alternative; the user chose direct merge with an issue.
- No build/test gate before pushing. The existing nightly build (`build-nightly.yml`, daily 04:00)
  is the safety net. Adding `assembleDefaultDebug` to this job would put a ~10-minute Gradle run on
  every weekly sync and fail the sync on unrelated dependency flakes.
- No PAT or deploy key. `GITHUB_TOKEN` is enough because the job only writes to its own repository.
- No change to `build-nightly.yml` or `deploy-docs.yml`.

## Context and References

- Workflow: `.github/workflows/sync-upstream.yml`.
- Upstream cadence: ~10 commits/week, mostly Weblate. Weekly is frequent enough that conflicts stay
  small and rare.
- `GITHUB_TOKEN` pushes do not trigger other workflows. A sync therefore does not redeploy docs or
  start a build. That is intended.
- `permissions: contents: write` (push) and `issues: write` (file/close the issue).
- `gh` CLI is preinstalled on `ubuntu-latest` and authenticates from `GH_TOKEN`.
- Existing workflows in this repo use `actions/checkout@v3`; this one uses `@v4`. No retrofit of the
  others (out of scope).

## Verification

Static, already run:

1. Every `run:` block extracted and checked with `bash -n` — all five parse.
2. Merge step exercised in a throwaway repo, both paths:
   - clean upstream change → `status=clean`, merge commit created, tree clean, upstream file present.
   - conflicting change → `status=conflict`, `conflicting.txt` lists the file, `git merge --abort`
     leaves no `MERGE_HEAD` and restores the pre-merge content.
3. Conflict-report step exercised with a stubbed `gh`, both branches:
   - no open issue → `gh issue create --title "Upstream sync conflict"`.
   - open issue present → `gh issue comment 42`.
   - search string renders as `in:title "Upstream sync conflict"`; file list renders as clean
     Markdown list items with no stray newlines.

Cannot be verified locally:

- The real schedule, the real `gh` API calls, and the push. These are only observable after the
  workflow is pushed to `origin/main`, via `workflow_dispatch` or the Monday schedule.

## Tasks

### T1 — Add the workflow

Depends on: none.

Create `.github/workflows/sync-upstream.yml` with:

- `on: schedule` (`30 4 * * 1`) and `workflow_dispatch`.
- `concurrency: sync-upstream`, `cancel-in-progress: false`.
- `permissions: contents: write`, `issues: write`.
- Steps: checkout `main` with `fetch-depth: 0`; set bot git identity; fetch upstream into
  `refs/remotes/upstream/main`; skip if already an ancestor; merge `--no-ff`; push on clean; file or
  comment on the issue and exit 1 on conflict.

Done when: the file exists and passes the static checks in **Verification**.

### T2 — Publish and smoke-test

Depends on: T1, and explicit approval to push.

1. Push `main` to `origin`.
2. Run the workflow once via `workflow_dispatch` (or `gh workflow run sync-upstream.yml`).
3. Expect a green run that reports "nothing to do" — `main` already contains `upstream/main`.
4. Next Monday's run is the first real test.

Done when: one manual run completes and its log shows the fetch and the already-up-to-date branch.

## Decisions Log

- **`GITHUB_TOKEN`, not a PAT.** Same-repo writes only; no secret to rotate.
- **Issue on conflict, plus a red run.** The red run is the nag; the issue is the work item with the
  file list and the commands. Filing an issue and exiting 0 would hide the failure.
- **Reuse one issue.** Search by title prefix, comment if open, create otherwise. Prevents a new
  issue every week while a conflict sits unresolved.
- **Close the issue on the next clean sync.** Prevents a stale issue lingering after a hand-fix.
- **Monday 04:30 UTC.** Offsets from the nightly build at 04:00 so the two do not compete.
- **`--no-ff` always.** A weekly merge commit even when `main` could fast-forward. Keeps one visible
  sync point per week and avoids history rewriting after the fork gains commits.
- **No build gate.** See Non-Goals. Revisit only if a bot merge ever lands broken code twice.

## Blockers

- Real end-to-end behaviour is unverified until the workflow runs on GitHub. That requires a push,
  which needs explicit approval.

## Handoff Notes

- If the bot merge ever lands something broken, do not weaken the workflow. Fix the merge locally,
  push, and let the next run continue.
- A failed run for a reason other than conflict (network, auth, push rejection) needs no issue; the
  red run is the signal.
- If upstream ever rewrites `main`, the merge step reports a conflict or an unrelated-histories
  failure; both end up in the same issue thread.

## Anti-Patterns

- Do not add `--force` or `-X ours` to the merge to make the job green.
- Do not let the job push to anything except the branch it checked out.
- Do not schedule it more often than weekly without a reason; upstream moves ~10 commits/week.

## Quality Checklist

- [x] T1 workflow written
- [x] `bash -n` clean on every `run:` block
- [x] Merge logic simulated for clean and conflict paths
- [x] Conflict report simulated for create and comment paths
- [ ] T2 pushed and smoke-tested on GitHub
- [ ] First scheduled run observed

## Related Documents

- `plans/Implemented/` — `03-upstream-sync-and-supersede.md` once its build check passes.
- `.github/workflows/build-nightly.yml` — the existing daily safety net.

## References

- `.github/workflows/sync-upstream.yml`
- `global-refs/HowToAI/misc/ai-friendly-planning.md`
