package de.mm20.launcher2.aitags

import de.mm20.launcher2.preferences.ai.AiTaggingSettingsData
import java.security.MessageDigest

/**
 * Everything needed to talk to an OpenAI-compatible endpoint. [apiKey] lives in encrypted
 * preferences and is never written to the settings data store.
 */
data class AiTaggingConnection(
    val baseUrl: String,
    val model: String,
    val apiKey: String?,
    val allowInsecureTls: Boolean,
    val requestTimeoutSeconds: Int,
) {
    val isConfigured: Boolean
        get() = normalizedBaseUrl() != null && model.isNotBlank()

    /**
     * Returns the base URL without a trailing slash, or null when it is not an http(s) URL.
     */
    fun normalizedBaseUrl(): String? {
        val trimmed = baseUrl.trim().trimEnd('/')
        return when {
            trimmed.startsWith("https://") && trimmed.length > "https://".length -> trimmed
            trimmed.startsWith("http://") && trimmed.length > "http://".length -> trimmed
            else -> null
        }
    }

    /**
     * Identifies the exact connection that was validated. Any change to the URL, model, key or TLS
     * setting produces a different fingerprint and therefore requires a new test.
     */
    val fingerprint: String
        get() = sha256Hex("$baseUrl|$model|${apiKey.orEmpty()}|$allowInsecureTls")
}

internal fun sha256Hex(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

fun AiTaggingSettingsData.toConnection(apiKey: String?): AiTaggingConnection = AiTaggingConnection(
    baseUrl = baseUrl,
    model = model,
    apiKey = apiKey?.takeIf { it.isNotBlank() },
    allowInsecureTls = allowInsecureTls,
    requestTimeoutSeconds = requestTimeoutSeconds,
)
