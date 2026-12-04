package de.mm20.launcher2.ui.settings.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.appcompat.app.AppCompatActivity
import de.mm20.launcher2.aitags.AiSecrets
import de.mm20.launcher2.aitags.AiTaggingFailure
import de.mm20.launcher2.aitags.AiTaggingPreview
import de.mm20.launcher2.aitags.AiTaggingProbeResult
import de.mm20.launcher2.aitags.AiTaggingRepository
import de.mm20.launcher2.aitags.toConnection
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.ai.AiTaggingSettings
import de.mm20.launcher2.preferences.ai.AiTaggingSettingsData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState

    data object Testing : ConnectionTestState

    data class Success(val models: List<String>) : ConnectionTestState

    data class Failure(val failure: AiTaggingFailure) : ConnectionTestState
}

class AiTaggingSettingsScreenVM : ViewModel(), KoinComponent {

    private val settings: AiTaggingSettings by inject()
    private val secrets: AiSecrets by inject()
    private val repository: AiTaggingRepository by inject()
    private val permissionsManager: PermissionsManager by inject()

    val settingsData: StateFlow<AiTaggingSettingsData> = settings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AiTaggingSettingsData(),
    )

    val runState = repository.runState

    private val _apiKey = MutableStateFlow(secrets.getApiKey().orEmpty())
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _credentialId = MutableStateFlow(secrets.getCredentialId())
    val credentialId: StateFlow<String> = _credentialId.asStateFlow()

    private val _testState = MutableStateFlow<ConnectionTestState>(ConnectionTestState.Idle)
    val testState: StateFlow<ConnectionTestState> = _testState.asStateFlow()

    private val _preview = MutableStateFlow<AiTaggingPreview?>(null)
    val preview: StateFlow<AiTaggingPreview?> = _preview.asStateFlow()

    /**
     * True below API 37, where Android has no local-network permission.
     */
    val hasLocalNetworkPermission = permissionsManager.hasPermission(PermissionGroup.LocalNetwork)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun requestLocalNetworkPermission(activity: AppCompatActivity) {
        permissionsManager.requestPermission(activity, PermissionGroup.LocalNetwork)
    }

    fun setEnabled(enabled: Boolean) = settings.setEnabled(enabled)

    fun setBaseUrl(url: String) = settings.setBaseUrl(url)

    fun setModel(model: String) = settings.setModel(model)

    fun setApiKey(apiKey: String) {
        val previous = secrets.getApiKey().orEmpty()
        if (apiKey.trim() == previous) {
            _apiKey.value = previous
            return
        }
        secrets.setApiKey(apiKey)
        // Store the normalized value so the connection fingerprint matches what a run uses.
        _apiKey.value = secrets.getApiKey().orEmpty()
        _credentialId.value = secrets.getCredentialId()
        settings.clearValidation()
    }

    fun setAllowNewTags(allow: Boolean) = settings.setAllowNewTags(allow)

    fun setProtectManualTags(protect: Boolean) = settings.setProtectManualTags(protect)

    fun setCompositeTags(composite: Boolean) = settings.setCompositeTags(composite)

    fun setMaxTags(maxTags: Int) = settings.setMaxTags(maxTags)

    fun setIncludeStoreLink(include: Boolean) = settings.setIncludeStoreLink(include)

    fun setRunOnInstall(run: Boolean) = settings.setRunOnInstall(run)

    fun setInstallDelaySeconds(seconds: Int) = settings.setInstallDelaySeconds(seconds)

    fun setRequestTimeoutSeconds(seconds: Int) = settings.setRequestTimeoutSeconds(seconds)

    fun setBatchSize(size: Int) = settings.setBatchSize(size)

    fun setAllowInsecureTls(allow: Boolean) = settings.setAllowInsecureTls(allow)

    fun testConnection() {
        if (_testState.value is ConnectionTestState.Testing) return
        viewModelScope.launch {
            _testState.value = ConnectionTestState.Testing
            val connection = settingsData.value.toConnection(
                apiKey = secrets.getApiKey(),
                credentialId = secrets.getCredentialId(),
            )
            _testState.value = when (val result = repository.probe(connection)) {
                is AiTaggingProbeResult.Success -> {
                    settings.setValidation(connection.fingerprint)
                    ConnectionTestState.Success(result.models)
                }

                is AiTaggingProbeResult.Failure -> ConnectionTestState.Failure(result.failure)
            }
        }
    }

    fun selectModel(model: String) = settings.setModel(model)

    fun loadPreview() {
        viewModelScope.launch {
            _preview.value = repository.preview()
        }
    }

    fun startRun() = repository.startRun()

    fun cancelRun() = repository.cancelRun()

    fun dismissRunResult() {
        repository.dismissRunResult()
        _preview.value = null
    }

    fun removeAllAiTags() = repository.deleteAllAiTags()
}
