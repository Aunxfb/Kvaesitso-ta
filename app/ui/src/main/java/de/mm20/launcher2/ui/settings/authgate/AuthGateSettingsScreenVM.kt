package de.mm20.launcher2.ui.settings.authgate

import android.app.KeyguardManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.icons.LauncherIcon
import de.mm20.launcher2.preferences.ui.AuthGateSettings
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.services.authgate.AuthGateService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class AuthGateSettingsScreenVM : ViewModel(), KoinComponent {
    private val authGateSettings: AuthGateSettings by inject()
    private val authGateService: AuthGateService by inject()
    private val appRepository: AppRepository by inject()
    private val iconService: IconService by inject()

    val allApps = appRepository.findMany().map {
        withContext(Dispatchers.Default) { it.sorted() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    val authRequiredKeys = authGateService.getAuthRequiredKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptySet())

    val gateHiddenItems = authGateSettings.gateHiddenItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    val gateLaunchEnabled = authGateSettings.gateLaunchEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    val sessionTimeout = authGateSettings.sessionTimeout
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), 0)

    fun setGateHiddenItems(enabled: Boolean) {
        authGateSettings.setGateHiddenItems(enabled)
    }

    fun setGateLaunchEnabled(enabled: Boolean) {
        authGateSettings.setGateLaunchEnabled(enabled)
    }

    fun setSessionTimeout(minutes: Int) {
        authGateSettings.setSessionTimeout(minutes)
    }

    fun setAuthRequired(searchable: SavableSearchable, required: Boolean) {
        authGateService.setAuthRequired(searchable, required)
    }

    fun getIcon(searchable: SavableSearchable, size: Int): Flow<LauncherIcon?> {
        return iconService.getIcon(searchable, size)
    }

    fun isDeviceSecure(context: Context): Boolean {
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return keyguardManager.isDeviceSecure
    }
}
