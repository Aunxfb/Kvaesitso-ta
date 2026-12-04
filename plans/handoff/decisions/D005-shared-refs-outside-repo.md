# D005: Shared references live outside the repo

Date: 2026-12-04
Status: accepted

## Decision
The `HowToAI` git submodule is removed. Shared references are loaded from the agent's global
`global-refs` tree (`@global-refs/HowToAI/...`), and `AGENTS.md` points there.

## Reason
The same reference tree already exists in the agent's global config, so the submodule was a duplicate
checkout plus three dead links for anyone reading the repo. It also added a submodule pointer to
every workspace commit for no benefit.

## Consequences
- Never re-add `HowToAI` as a submodule. If a reference is missing, add it to the global tree, not to
  this repo.
- `.gitmodules` and `.git/modules/HowToAI` are gone; `.gitmodules` should not reappear.
