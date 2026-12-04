package de.mm20.launcher2.aitags

import de.mm20.launcher2.preferences.ai.AiTaggingSettingsData
import java.security.MessageDigest

/**
 * Everything needed to talk to an OpenAI-compatible endpoint. [apiKey] lives in encrypted
 * preferences and is never written to the settings data store.
 *
 * [credentialId] is a random value stored next to the key in the same encrypted preferences. It
 * changes whenever the key changes, which lets the persisted validation fingerprint change without
 * putting any key-derived digest into the cleartext settings file.
 */
data class AiTaggingConnection(
    val baseUrl: String,
    val model: String,
    val apiKey: String?,
    val credentialId: String?,
    val allowInsecureTls: Boolean,
    val requestTimeoutSeconds: Int,
) {
    val isConfigured: Boolean
        get() = normalizedBaseUrl() != null && model.isNotBlank()

    /**
     * Returns the request prefix without a trailing slash, or null when it is not an http(s) URL.
     *
     * The client appends `/models` and `/chat/completions` to this value, so it must be everything
     * up to but not including `/chat/completions` — for most providers that means it ends with
     * `/v1`. A pasted full endpoint is accepted and the suffix is removed.
     */
    fun normalizedBaseUrl(): String? {
        val trimmed = baseUrl.trim()
            .trimEnd('/')
            .removeSuffix("/chat/completions")
            .trimEnd('/')
        return when {
            trimmed.startsWith("https://") && trimmed.length > "https://".length -> trimmed
            trimmed.startsWith("http://") && trimmed.length > "http://".length -> trimmed
            else -> null
        }
    }

    /**
     * Identifies the exact connection that was validated. The fingerprint is persisted in the
     * cleartext settings file, so it must not be a digest of the API key: anyone holding a backup
     * could brute-force a weak key against it. [credentialId] is random and key-independent.
     */
    val fingerprint: String
        get() = sha256Hex(
            "${normalizedBaseUrl() ?: baseUrl}|$model|${credentialId.orEmpty()}|$allowInsecureTls"
        )

    /** Keeps the key out of logs and crash reports. */
    override fun toString(): String =
        "AiTaggingConnection(baseUrl=$baseUrl, model=$model, " +
                "apiKey=${if (apiKey.isNullOrBlank()) "null" else "***"}, " +
                "allowInsecureTls=$allowInsecureTls, " +
                "requestTimeoutSeconds=$requestTimeoutSeconds)"
}

internal fun sha256Hex(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

fun AiTaggingSettingsData.toConnection(
    apiKey: String?,
    credentialId: String?,
): AiTaggingConnection = AiTaggingConnection(
    baseUrl = baseUrl,
    model = model,
    apiKey = apiKey?.takeIf { it.isNotBlank() },
    credentialId = credentialId,
    allowInsecureTls = allowInsecureTls,
    requestTimeoutSeconds = requestTimeoutSeconds,
)
