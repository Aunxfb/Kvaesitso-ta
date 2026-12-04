package de.mm20.launcher2.aitags

import kotlinx.coroutines.CancellationException

sealed interface AiTaggingProbeResult {
    /**
     * The endpoint accepted the request. [models] is empty when the endpoint has no /models route.
     */
    data class Success(val models: List<String>) : AiTaggingProbeResult

    data class Failure(val failure: AiTaggingFailure) : AiTaggingProbeResult
}

/**
 * Verifies URL, credentials and model without sending any app data.
 */
suspend fun probeConnection(connection: AiTaggingConnection): AiTaggingProbeResult {
    if (!connection.isConfigured) {
        return AiTaggingProbeResult.Failure(AiTaggingFailure.NotConfigured)
    }
    val client = ChatCompletionsClient(connection)
    return try {
        client.probe()
    } catch (e: CancellationException) {
        throw e
    } finally {
        client.close()
    }
}
