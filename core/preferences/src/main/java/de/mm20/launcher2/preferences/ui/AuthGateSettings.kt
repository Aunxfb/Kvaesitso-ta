package de.mm20.launcher2.preferences.ui

import de.mm20.launcher2.preferences.LauncherDataStore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class AuthGateSettings internal constructor(
    private val launcherDataStore: LauncherDataStore,
) {
    val gateHiddenItems
        get() = launcherDataStore.data.map { it.authGateHiddenItems }.distinctUntilChanged()

    fun setGateHiddenItems(gateHiddenItems: Boolean) {
        launcherDataStore.update {
            it.copy(authGateHiddenItems = gateHiddenItems)
        }
    }

    val gateLaunchEnabled
        get() = launcherDataStore.data.map { it.authGateLaunchEnabled }.distinctUntilChanged()

    fun setGateLaunchEnabled(gateLaunchEnabled: Boolean) {
        launcherDataStore.update {
            it.copy(authGateLaunchEnabled = gateLaunchEnabled)
        }
    }

    val sessionTimeout
        get() = launcherDataStore.data.map { it.authSessionTimeoutMinutes }.distinctUntilChanged()

    fun setSessionTimeout(sessionTimeoutMinutes: Int) {
        launcherDataStore.update {
            it.copy(authSessionTimeoutMinutes = sessionTimeoutMinutes)
        }
    }
}
