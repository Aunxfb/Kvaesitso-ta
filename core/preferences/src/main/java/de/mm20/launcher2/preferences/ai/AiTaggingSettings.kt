package de.mm20.launcher2.preferences.ai

import de.mm20.launcher2.preferences.LauncherDataStore
import de.mm20.launcher2.preferences.LauncherSettingsData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

data class AiTaggingSettingsData(
    val enabled: Boolean = false,
    val baseUrl: String = "",
    val model: String = "",
    val allowNewTags: Boolean = false,
    val protectManualTags: Boolean = true,
    val compositeTags: Boolean = false,
    val maxTags: Int = 1,
    val includeStoreLink: Boolean = false,
    val runOnInstall: Boolean = true,
    val installDelaySeconds: Int = 120,
    val requestTimeoutSeconds: Int = 180,
    val batchSize: Int = 20,
    val allowInsecureTls: Boolean = false,
    val validationFingerprint: String = "",
    val validatedAt: Long = 0L,
    val lastInstallScanAt: Long = 0L,
    val lastRunAt: Long = 0L,
    val lastRunTagged: Int = 0,
    val lastRunTotal: Int = 0,
)

class AiTaggingSettings internal constructor(
    private val launcherDataStore: LauncherDataStore,
) : Flow<AiTaggingSettingsData> by (
        launcherDataStore.data.map {
            AiTaggingSettingsData(
                enabled = it.aiTaggingEnabled,
                baseUrl = it.aiTaggingBaseUrl,
                model = it.aiTaggingModel,
                allowNewTags = it.aiTaggingAllowNewTags,
                protectManualTags = it.aiTaggingProtectManualTags,
                compositeTags = it.aiTaggingCompositeTags,
                maxTags = it.aiTaggingMaxTags,
                includeStoreLink = it.aiTaggingIncludeStoreLink,
                runOnInstall = it.aiTaggingRunOnInstall,
                installDelaySeconds = it.aiTaggingInstallDelaySeconds,
                requestTimeoutSeconds = it.aiTaggingRequestTimeoutSeconds,
                batchSize = it.aiTaggingBatchSize,
                allowInsecureTls = it.aiTaggingAllowInsecureTls,
                validationFingerprint = it.aiTaggingValidationFingerprint,
                validatedAt = it.aiTaggingValidatedAt,
                lastInstallScanAt = it.aiTaggingLastInstallScanAt,
                lastRunAt = it.aiTaggingLastRunAt,
                lastRunTagged = it.aiTaggingLastRunTagged,
                lastRunTotal = it.aiTaggingLastRunTotal,
            )
        }.distinctUntilChanged()
        ) {

    fun setEnabled(enabled: Boolean) {
        launcherDataStore.update {
            it.copy(
                aiTaggingEnabled = enabled,
                // Only apps installed after opting in are considered by the on-install trigger.
                aiTaggingLastInstallScanAt = if (enabled && !it.aiTaggingEnabled) {
                    System.currentTimeMillis()
                } else {
                    it.aiTaggingLastInstallScanAt
                },
            )
        }
    }

    fun setBaseUrl(baseUrl: String) {
        launcherDataStore.update {
            it.copy(
                aiTaggingBaseUrl = baseUrl.trim(),
            ).withoutValidation()
        }
    }

    fun setModel(model: String) {
        launcherDataStore.update {
            it.copy(
                aiTaggingModel = model.trim(),
            ).withoutValidation()
        }
    }

    fun setAllowInsecureTls(allow: Boolean) {
        launcherDataStore.update {
            it.copy(
                aiTaggingAllowInsecureTls = allow,
            ).withoutValidation()
        }
    }

    fun setValidation(fingerprint: String) {
        launcherDataStore.update {
            it.copy(
                aiTaggingValidationFingerprint = fingerprint,
                aiTaggingValidatedAt = System.currentTimeMillis(),
            )
        }
    }

    /**
     * Invalidates the stored connection validation. Called when a field that is part of the
     * validation fingerprint changes, including the API key which is stored outside the data store.
     */
    fun clearValidation() {
        launcherDataStore.update { it.withoutValidation() }
    }

    fun setAllowNewTags(allow: Boolean) {
        launcherDataStore.update { it.copy(aiTaggingAllowNewTags = allow) }
    }

    fun setProtectManualTags(protect: Boolean) {
        launcherDataStore.update { it.copy(aiTaggingProtectManualTags = protect) }
    }

    fun setCompositeTags(composite: Boolean) {
        launcherDataStore.update { it.copy(aiTaggingCompositeTags = composite) }
    }

    fun setMaxTags(maxTags: Int) {
        launcherDataStore.update { it.copy(aiTaggingMaxTags = maxTags.coerceIn(1, 5)) }
    }

    fun setIncludeStoreLink(include: Boolean) {
        launcherDataStore.update { it.copy(aiTaggingIncludeStoreLink = include) }
    }

    fun setRunOnInstall(run: Boolean) {
        launcherDataStore.update { it.copy(aiTaggingRunOnInstall = run) }
    }

    fun setInstallDelaySeconds(seconds: Int) {
        launcherDataStore.update { it.copy(aiTaggingInstallDelaySeconds = seconds.coerceAtLeast(0)) }
    }

    fun setRequestTimeoutSeconds(seconds: Int) {
        launcherDataStore.update {
            it.copy(aiTaggingRequestTimeoutSeconds = seconds.coerceIn(10, 600))
        }
    }

    fun setBatchSize(size: Int) {
        launcherDataStore.update { it.copy(aiTaggingBatchSize = size.coerceIn(1, 50)) }
    }

    fun setLastInstallScanAt(timestamp: Long) {
        launcherDataStore.update { it.copy(aiTaggingLastInstallScanAt = timestamp) }
    }

    fun setLastRun(tagged: Int, total: Int) {
        launcherDataStore.update {
            it.copy(
                aiTaggingLastRunAt = System.currentTimeMillis(),
                aiTaggingLastRunTagged = tagged,
                aiTaggingLastRunTotal = total,
            )
        }
    }

    private fun LauncherSettingsData.withoutValidation() =
        copy(
            // An enabled feature with an unvalidated connection would fail on every run.
            aiTaggingEnabled = false,
            aiTaggingValidationFingerprint = "",
            aiTaggingValidatedAt = 0L,
        )
}
