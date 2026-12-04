# D003: Authgate policy lives in the UI layer

Date: 2026-12-04
Status: accepted

## Decision
The supersede check (`SavableSearchable.isOsAppLockEnabled(...)`) lives in `app:ui` — at
`LaunchComponent`, `SearchVM`, and `SearchableItemVM` — not inside `AuthGateServiceImpl`.

## Reason
`services/*` are meant to depend on `core:base` interfaces, and `core:applock` is a concrete
implementation. Putting the policy in the service would drag that dependency into the service layer
and make the gate untestable without the OS.

## Consequences
- `services/authgate` gains no dependency on `core:applock`.
- `app:ui` already depends on `core:applock` (upstream's commit added it); do not duplicate it.
- The hidden-items gate in `LauncherSearchBar.kt` is out of scope for this policy and must not be
  touched by it.
