package de.mm20.launcher2.aitags

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiTaggingConnectionTest {

    private fun connection(
        baseUrl: String = "http://localhost:11434/v1",
        model: String = "llama3",
        apiKey: String? = null,
        credentialId: String? = "credential-a",
        allowInsecureTls: Boolean = false,
    ) = AiTaggingConnection(
        baseUrl = baseUrl,
        model = model,
        apiKey = apiKey,
        credentialId = credentialId,
        allowInsecureTls = allowInsecureTls,
        requestTimeoutSeconds = 180,
    )

    @Test
    fun `fingerprint is stable for the same inputs`() {
        assertEquals(connection().fingerprint, connection().fingerprint)
    }

    @Test
    fun `fingerprint changes with the base url`() {
        assertNotEquals(connection().fingerprint, connection(baseUrl = "http://other:8080/v1").fingerprint)
    }

    @Test
    fun `fingerprint changes with the model`() {
        assertNotEquals(connection().fingerprint, connection(model = "mistral").fingerprint)
    }

    @Test
    fun `fingerprint changes with the tls setting`() {
        assertNotEquals(connection().fingerprint, connection(allowInsecureTls = true).fingerprint)
    }

    @Test
    fun `fingerprint changes when the credential is rotated`() {
        assertNotEquals(connection().fingerprint, connection(credentialId = "credential-b").fingerprint)
    }

    @Test
    fun `fingerprint is not derived from the api key`() {
        // The fingerprint is persisted in cleartext settings; it must not be a digest of the key.
        assertEquals(
            connection(apiKey = "old-key").fingerprint,
            connection(apiKey = "new-key").fingerprint,
        )
    }

    @Test
    fun `base url strips a trailing chat completions suffix`() {
        assertEquals(
            "https://api.openai.com/v1",
            connection(baseUrl = "https://api.openai.com/v1/chat/completions").normalizedBaseUrl(),
        )
        assertEquals(
            "https://api.openai.com/v1",
            connection(baseUrl = "https://api.openai.com/v1/chat/completions/").normalizedBaseUrl(),
        )
    }

    @Test
    fun `base url strips trailing slashes`() {
        assertEquals(
            "http://localhost:11434/v1",
            connection(baseUrl = "http://localhost:11434/v1//").normalizedBaseUrl(),
        )
    }

    @Test
    fun `non http base urls are rejected`() {
        assertNull(connection(baseUrl = "localhost:11434").normalizedBaseUrl())
    }

    @Test
    fun `equivalent base urls produce the same fingerprint`() {
        assertEquals(
            connection(baseUrl = "https://api.openai.com/v1").fingerprint,
            connection(baseUrl = "https://api.openai.com/v1/chat/completions").fingerprint,
        )
    }

    @Test
    fun `toString does not expose the api key`() {
        val text = connection(apiKey = "super-secret-key").toString()
        assertFalse(text.contains("super-secret-key"))
    }
}
