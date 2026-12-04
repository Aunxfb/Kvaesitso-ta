package de.mm20.launcher2.aitags

/**
 * Why an AI tagging request could not be completed.
 *
 * These are typed so the UI can map them to strings; [message] is for logs only and never contains
 * the API key, the prompt or the response body.
 *
 * Plain `object` rather than `data object`: Kotlin 2.4.21 crashes compiling a `data object` whose
 * supertype is an exception.
 */
sealed class AiTaggingFailure(message: String) : Exception(message) {
    object Disabled : AiTaggingFailure("AI tagging is disabled")

    object NotConfigured : AiTaggingFailure("Base URL or model is missing")

    object NotValidated : AiTaggingFailure("Connection has not been validated")

    object NoTagsAvailable : AiTaggingFailure("No tags exist and new tags are not allowed")

    object Unauthorized : AiTaggingFailure("Authentication failed")

    data class ModelNotFound(val model: String) : AiTaggingFailure("Model not found")

    object Tls : AiTaggingFailure("TLS handshake failed")

    object Timeout : AiTaggingFailure("Request timed out")

    object Network : AiTaggingFailure("Network request failed")

    object LocalNetworkPermission :
        AiTaggingFailure("Local network access is not permitted")

    object RateLimited : AiTaggingFailure("Rate limited")

    data class Server(val status: Int) : AiTaggingFailure("Server error")

    data class BadRequest(val status: Int) : AiTaggingFailure("Request rejected")

    object InvalidResponse : AiTaggingFailure("Response was not valid JSON")

    object Unexpected : AiTaggingFailure("Unexpected error")
}
