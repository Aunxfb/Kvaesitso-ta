# D004: Weekly sync merges directly and files an issue on conflict

Date: 2026-12-04
Status: accepted

## Decision
`.github/workflows/sync-upstream.yml` runs weekly (Monday 04:30 UTC), merges `MM2-0/Kvaesitso@main`
into `main`, pushes on a clean merge, and on conflict pushes nothing and files or updates a single
issue titled `Upstream sync conflict`. No pull-request flow. No build gate.

## Reason
Upstream moves ~10 commits/week, mostly Weblate. Weekly keeps conflicts small. A bot cannot resolve a
semantic conflict, so the only safe failure mode is "stop and tell a human".

## Consequences
- `GITHUB_TOKEN` with `contents: write` and `issues: write` is the whole auth story. No PAT, no
  secret to rotate.
- The workflow keeps one issue open across weeks and closes it on the next clean sync. Do not file a
  new issue per run.
- Pushes made with `GITHUB_TOKEN` do not trigger other workflows; a sync will not redeploy docs or
  start a build.
- Do not hand-merge before checking that issue; a manual merge creates a second merge commit when
  the bot runs next.
- If a bot merge ever lands broken code, fix forward. Do not add `--force`, `-X ours`, or a build
  gate as a reaction.
