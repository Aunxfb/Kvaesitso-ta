# Handoff

Conventions for `sessions/` and `decisions/`. Read this before the other two directories.

## sessions/

One file per working session: `YYYY-MM-DD-topic.md`. Never edited after the session ends.
To correct or extend an old handoff, start a new session file; do not patch history.

Sections, in this order:

- **Done** — what landed, with commit hashes.
- **Open** — what is unfinished, and what happens if it stays unfinished.
- **Next command** — the literal command the next session should run first, if any.
- **Traps** — things that already cost time.

Keep each file short. It is a starting point for the next session, not a transcript.

## decisions/

One file per standing decision: `DNNN-topic.md`, numbered from `D001`, immutable once written.

Sections, in this order:

- `Date:`
- `Status:` — `accepted`, or `superseded by DNNN`.
- **Decision** — what was chosen, in one or two sentences.
- **Reason** — why, in one or two sentences.
- **Consequences** — what follows from it, especially what must not be done.

A reversal is a new decision file that names what it supersedes. Never edit an old one.

## Boundaries

- Task progress belongs in `plans/ToDo/` and `plans/Implemented/`. It does not belong here.
- No secrets, keys, tokens, or personal file paths.
- Nothing here may contradict `git log`. If it does, this directory is wrong.
- `plans/handoff/` is append-only history, not a plan. It never moves to `Implemented/`.
