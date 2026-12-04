# D002: The OS app lock supersedes the per-app gate

Date: 2026-12-04
Status: accepted

## Decision
Where Android 17.2's system app lock (`core/applock`, `AppLockState.isEnabled`) is enabled for an
app, the launcher skips its own `services/authgate` launch prompt. The hidden-items reveal gate is
never skipped.

## Reason
Two prompts for one launch. The OS lock also covers recents and other entry points, so for app
launches it is strictly stronger. It has no equivalent for revealing hidden items, which is the
fork's reason to exist.

## Consequences
- `services/authgate` stays. It still covers Android < 17.2 and every hidden-item reveal.
- The predicate is `isEnabled`, not `isSupported`. Hiding the fork's switch whenever the OS merely
  *supports* locking would silently unprotect apps the user has not actually locked.
- On an Android 17.0 device this branch never fires (`SDK_INT_FULL < CINNAMON_BUN_2`); it is
  insurance for 17.2+, and cannot be tested on the current handset.
