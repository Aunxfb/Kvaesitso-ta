package de.mm20.launcher2.aitags

import de.mm20.launcher2.database.AppDatabase
import de.mm20.launcher2.database.entities.CustomAttributeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

interface AiTaggingRepository {
    /**
     * Survives the settings screen: a run started there keeps going when the screen is closed.
     */
    val runState: StateFlow<AiTaggingRunState>

    /** Network-free. */
    suspend fun preview(): AiTaggingPreview

    /** Sends no app data. */
    suspend fun probe(connection: AiTaggingConnection): AiTaggingProbeResult

    fun startRun()

    fun cancelRun()

    fun dismissRunResult()

    suspend fun runOnInstall()

    fun deleteAllAiTags()
}

internal class AiTaggingRepositoryImpl(
    private val appDatabase: AppDatabase,
    private val runner: AiTaggingRunner,
) : AiTaggingRepository {

    private val scope = CoroutineScope(Job() + Dispatchers.Default)

    private val _runState = MutableStateFlow<AiTaggingRunState>(AiTaggingRunState.Idle)
    override val runState: StateFlow<AiTaggingRunState> = _runState.asStateFlow()

    private var runJob: Job? = null

    override suspend fun preview(): AiTaggingPreview = runner.preview()

    override suspend fun probe(connection: AiTaggingConnection): AiTaggingProbeResult =
        probeConnection(connection)

    override fun startRun() {
        if (runJob?.isActive == true) return
        runJob = scope.launch {
            _runState.value = AiTaggingRunState.Running(
                AiTaggingProgress(phase = AiTaggingPhase.Preparing)
            )
            val result = try {
                runner.run { progress ->
                    _runState.value = AiTaggingRunState.Running(progress)
                }
            } catch (e: CancellationException) {
                AiTaggingResult(cancelled = true)
            } catch (e: Exception) {
                AiTaggingResult(failure = AiTaggingFailure.Unexpected)
            }
            _runState.value = AiTaggingRunState.Finished(result)
        }
    }

    override fun cancelRun() {
        runJob?.cancel()
    }

    override fun dismissRunResult() {
        if (_runState.value !is AiTaggingRunState.Running) {
            _runState.value = AiTaggingRunState.Idle
        }
    }

    override suspend fun runOnInstall() {
        runner.runOnInstall()
    }

    override fun deleteAllAiTags() {
        scope.launch {
            appDatabase.customAttrsDao()
                .deleteTagsBySource(CustomAttributeSource.Ai.value)
        }
    }
}
