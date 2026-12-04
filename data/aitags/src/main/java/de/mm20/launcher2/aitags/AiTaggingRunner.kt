package de.mm20.launcher2.aitags

import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import de.mm20.launcher2.applications.AppRepository
import de.mm20.launcher2.database.AppDatabase
import de.mm20.launcher2.database.entities.CustomAttributeSource
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.ai.AiTaggingSettings
import de.mm20.launcher2.preferences.ai.AiTaggingSettingsData
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

internal class AiTaggingRunner(
    private val context: Context,
    private val appRepository: AppRepository,
    private val searchableRepository: SavableSearchableRepository,
    private val appDatabase: AppDatabase,
    private val settings: AiTaggingSettings,
    private val secrets: AiSecrets,
    private val permissionsManager: PermissionsManager,
) {

    fun connection(state: AiTaggingSettingsData): AiTaggingConnection = AiTaggingConnection(
        baseUrl = state.baseUrl,
        model = state.model,
        apiKey = secrets.getApiKey(),
        credentialId = secrets.getCredentialId(),
        allowInsecureTls = state.allowInsecureTls,
        requestTimeoutSeconds = state.requestTimeoutSeconds,
    )

    /**
     * Verifies the connection without app data. Local endpoints are refused up front when Android
     * blocks local-network access, because the OS reports the block as a timeout.
     */
    suspend fun probe(connection: AiTaggingConnection): AiTaggingProbeResult {
        blockReason(connection)?.let { return AiTaggingProbeResult.Failure(it) }
        return probeConnection(connection)
    }

    private suspend fun blockReason(connection: AiTaggingConnection): AiTaggingFailure? {
        if (!isLocalNetworkHost(connection.baseUrl)) return null
        // Returns true below API 37, where the local-network permission does not exist.
        val granted = permissionsManager.hasPermission(PermissionGroup.LocalNetwork).first()
        return if (granted) null else AiTaggingFailure.LocalNetworkPermission
    }

    suspend fun preview(): AiTaggingPreview {
        val state = settings.first()
        val apps = loadCandidateApps()
        val userTags = tagsByKey(CustomAttributeSource.User)
        val aiTags = tagsByKey(CustomAttributeSource.Ai)
        val candidates = selectCandidates(
            apps = apps,
            userTags = userTags,
            aiTags = aiTags,
            protectManualTags = state.protectManualTags,
            compositeTags = state.compositeTags,
            maxTags = state.maxTags,
        )
        return AiTaggingPreview(
            totalApps = apps.size,
            eligible = candidates.size,
            replace = candidates.count { it is AiTaggingCandidate.Replace },
            untagged = candidates.count { it.app.key !in userTags && it.app.key !in aiTags },
            skipped = apps.size - candidates.size,
            hasTags = hasAnyTag(),
        )
    }

    /**
     * @param maxBatches null processes every candidate, a number caps the run. The on-install
     * trigger uses one batch so it stays inside WorkManager's execution limit.
     * @param apps optional pre-filtered app list; defaults to every eligible installed app.
     */
    suspend fun run(
        maxBatches: Int? = null,
        apps: List<Application>? = null,
        onProgress: (AiTaggingProgress) -> Unit = {},
    ): AiTaggingResult {
        val state = settings.first()
        if (!state.enabled) return AiTaggingResult(failure = AiTaggingFailure.Disabled)

        val connection = connection(state)
        if (!connection.isConfigured) {
            return AiTaggingResult(failure = AiTaggingFailure.NotConfigured)
        }
        if (state.validationFingerprint != connection.fingerprint) {
            return AiTaggingResult(failure = AiTaggingFailure.NotValidated)
        }
        blockReason(connection)?.let { return AiTaggingResult(failure = it) }

        val candidateApps = apps ?: loadCandidateApps()
        val userTags = tagsByKey(CustomAttributeSource.User)
        val aiTags = tagsByKey(CustomAttributeSource.Ai)
        val candidates = selectCandidates(
            apps = candidateApps,
            userTags = userTags,
            aiTags = aiTags,
            protectManualTags = state.protectManualTags,
            compositeTags = state.compositeTags,
            maxTags = state.maxTags,
        )
        if (candidates.isEmpty()) return AiTaggingResult(total = candidateApps.size)

        val existingTags = appDatabase.customAttrsDao().getAllTags().first()
        if (existingTags.isEmpty() && !state.allowNewTags) {
            return AiTaggingResult(
                total = candidates.size,
                failure = AiTaggingFailure.NoTagsAvailable,
            )
        }

        val total = candidates.size
        var tagged = 0
        var noMatch = 0
        var failed = 0
        var processed = 0

        onProgress(AiTaggingProgress(phase = AiTaggingPhase.Preparing, total = total))

        val client = ChatCompletionsClient(connection)
        val resolver = TagResolver(existingTags, state.allowNewTags, state.maxTags)
        val promptBuilder = PromptBuilder(state.allowNewTags, state.maxTags)
        val batchSize = state.batchSize.coerceIn(1, 50)

        try {
            when (val probe = client.probe()) {
                is AiTaggingProbeResult.Failure -> {
                    persistLastRun(tagged, total)
                    return AiTaggingResult(total = total, failure = probe.failure)
                }

                is AiTaggingProbeResult.Success -> Unit
            }

            for ((batchIndex, batch) in candidates.chunked(batchSize).withIndex()) {
                if (maxBatches != null && batchIndex >= maxBatches) break
                coroutineContext.ensureActive()

                val promptApps = batch.map { it.app.toPromptApp(state.includeStoreLink) }
                onProgress(
                    AiTaggingProgress(
                        phase = AiTaggingPhase.WaitingForModel,
                        processed = processed,
                        total = total,
                        tagged = tagged,
                        currentAppLabel = batch.first().app.label,
                    )
                )

                val content = client.complete(
                    promptBuilder.messages(promptApps, resolver.currentTags()),
                    jsonMode = true,
                )
                val proposedTags = ResponseParser.parse(content)

                onProgress(
                    AiTaggingProgress(
                        phase = AiTaggingPhase.Writing,
                        processed = processed,
                        total = total,
                        tagged = tagged,
                        currentAppLabel = batch.first().app.label,
                    )
                )

                for (candidate in batch) {
                    coroutineContext.ensureActive()
                    val app = candidate.app
                    val proposed = proposedTags[app.componentName.packageName]
                    if (proposed.isNullOrEmpty()) {
                        noMatch++
                    } else {
                        val current = userTags[app.key].orEmpty() + aiTags[app.key].orEmpty()
                        val resolved = resolver.resolve(proposed, current)
                        if (resolved.isEmpty()) {
                            noMatch++
                        } else {
                            try {
                                write(candidate, resolved)
                                tagged++
                            } catch (e: RuntimeException) {
                                // One app failing must not discard tags already written for others.
                                failed++
                            }
                        }
                    }
                    processed++
                    onProgress(
                        AiTaggingProgress(
                            phase = AiTaggingPhase.Writing,
                            processed = processed,
                            total = total,
                            tagged = tagged,
                            currentAppLabel = app.label,
                        )
                    )
                }
            }

            persistLastRun(tagged, total)
            onProgress(
                AiTaggingProgress(
                    phase = AiTaggingPhase.Done,
                    processed = processed,
                    total = total,
                    tagged = tagged,
                )
            )
            return AiTaggingResult(
                total = total,
                tagged = tagged,
                noMatch = noMatch,
                failed = failed,
            )
        } catch (e: CancellationException) {
            persistLastRun(tagged, total)
            return AiTaggingResult(
                total = total,
                tagged = tagged,
                noMatch = noMatch,
                failed = failed,
                cancelled = true,
            )
        } catch (e: AiTaggingFailure) {
            persistLastRun(tagged, total)
            return AiTaggingResult(
                total = total,
                tagged = tagged,
                noMatch = noMatch,
                failed = failed,
                failure = e,
            )
        } finally {
            client.close()
        }
    }

    /**
     * Handles an install event. Only apps installed after the last successful scan are considered,
     * at most one batch is processed, and failures are not retried. The manual run picks the app up
     * later.
     */
    suspend fun runOnInstall(): AiTaggingResult {
        val state = settings.first()
        if (!state.enabled || !state.runOnInstall) return AiTaggingResult()

        val connection = connection(state)
        if (!connection.isConfigured || state.validationFingerprint != connection.fingerprint) {
            return AiTaggingResult()
        }

        // Without a marker there is no baseline, so anything already installed is ignored.
        if (state.lastInstallScanAt <= 0L) {
            settings.setLastInstallScanAt(System.currentTimeMillis())
            return AiTaggingResult()
        }

        // Apps installed after this point are picked up by the next scan, not this one.
        val scanStartedAt = System.currentTimeMillis()
        val newlyInstalled = loadCandidateApps()
            .filter { app ->
                val installedAt = firstInstallTime(app.componentName.packageName)
                installedAt != null && installedAt > state.lastInstallScanAt
            }
            .distinctBy { it.componentName.packageName }

        val result = run(maxBatches = 1, apps = newlyInstalled)
        if (result.failure == null) {
            settings.setLastInstallScanAt(scanStartedAt)
        }
        return result
    }

    private suspend fun write(candidate: AiTaggingCandidate, tags: List<String>) {
        val app = candidate.app
        // getItemsForTag resolves keys through Searchable, and cleanup drops attributes that have
        // no Searchable row, so the row must exist before the first tag is written.
        searchableRepository.insertIfAbsent(app)
        val dao = appDatabase.customAttrsDao()
        val source = CustomAttributeSource.Ai.value
        when (candidate) {
            is AiTaggingCandidate.Add -> for (tag in tags) {
                dao.addTagIfAbsent(app.key, tag, source)
            }

            is AiTaggingCandidate.Replace -> dao.replaceTags(app.key, tags, source)
        }
    }

    private suspend fun loadCandidateApps(): List<Application> {
        val hiddenKeys = searchableRepository
            .getKeys(
                minVisibility = VisibilityLevel.Hidden,
                maxVisibility = VisibilityLevel.Hidden,
            )
            .first()
            .toSet()
        val self = Process.myUserHandle()
        return appRepository.findMany().first()
            .filter { app ->
                app.user == self && !app.isPrivate && app.key !in hiddenKeys
            }
    }

    private suspend fun tagsByKey(source: CustomAttributeSource): Map<String, List<String>> =
        appDatabase.customAttrsDao()
            .getTagsBySource(source.value)
            .first()
            .groupBy({ it.key }, { it.value })

    private suspend fun hasAnyTag(): Boolean =
        appDatabase.customAttrsDao().getAllTags().first().isNotEmpty()

    private fun firstInstallTime(packageName: String): Long? = try {
        context.packageManager.getPackageInfo(packageName, 0).firstInstallTime
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    private fun Application.toPromptApp(includeStoreLink: Boolean): PromptApp = PromptApp(
        packageName = componentName.packageName,
        label = label,
        storeUrl = if (includeStoreLink) getStoreDetails(context)?.url else null,
    )

    /**
     * Cancellation and failures still record what was applied; the coroutine may already be
     * cancelled, so the write is uncancellable.
     */
    private suspend fun persistLastRun(tagged: Int, total: Int) {
        withContext(NonCancellable) {
            settings.setLastRun(tagged, total)
        }
    }
}
