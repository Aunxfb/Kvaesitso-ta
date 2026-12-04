package de.mm20.launcher2.ui.ktx

import de.mm20.launcher2.applock.AppLockManager
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SavableSearchable
import kotlinx.coroutines.flow.first

/**
 * Whether the OS-level app lock (Android 17.2+) is currently active for this item.
 *
 * When it is, the launch itself triggers the system's own unlock prompt, so the launcher must not
 * add a second one. Non-app searchables are never OS-locked.
 */
suspend fun SavableSearchable.isOsAppLockEnabled(appLockManager: AppLockManager): Boolean {
    if (this !is Application) return false
    return appLockManager.getAppLockState(this).first().isEnabled
}
