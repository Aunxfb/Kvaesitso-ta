package de.mm20.launcher2.aitags

import de.mm20.launcher2.serialization.Json
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.IOException
import java.net.SocketTimeoutException
import java.security.SecureRandom
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

@Serializable
data class ChatMessage(
    val role: String,
    val content: String,
)

@Serializable
internal data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Double? = null,
    @SerialName("max_tokens") val maxTokens: Int? = null,
    @SerialName("response_format") val responseFormat: ResponseFormat? = null,
)

@Serializable
internal data class ResponseFormat(val type: String = "json_object")

@Serializable
internal data class ChatResponse(
    val choices: List<ChatChoice> = emptyList(),
    val error: ApiError? = null,
)

@Serializable
internal data class ChatChoice(
    val message: ChatResponseMessage? = null,
)

@Serializable
internal data class ChatResponseMessage(
    val content: String? = null,
)

@Serializable
internal data class ApiError(
    val message: String? = null,
    val type: String? = null,
    val code: String? = null,
)

@Serializable
internal data class ModelsResponse(
    val data: List<ModelEntry> = emptyList(),
)

@Serializable
internal data class ModelEntry(
    val id: String = "",
)

/**
 * Minimal OpenAI-compatible client.
 *
 * Timeouts are explicit: Ktor has no request timeout by default, and a local model may take
 * minutes to answer. Response bodies are never logged.
 */
internal class ChatCompletionsClient(
    private val connection: AiTaggingConnection,
) {
    private val json = Json.Lenient

    private val httpClient: HttpClient by lazy {
        HttpClient(OkHttp) {
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                val timeoutMillis = connection.requestTimeoutSeconds * 1000L
                socketTimeoutMillis = timeoutMillis
                requestTimeoutMillis = timeoutMillis
            }
            engine {
                config {
                    if (connection.allowInsecureTls) {
                        val trustManager = trustAllTrustManager
                        sslSocketFactory(trustAllSocketFactory, trustManager)
                        hostnameVerifier { _, _ -> true }
                    }
                }
            }
        }
    }

    fun close() {
        httpClient.close()
    }

    /**
     * Verifies URL, credentials and model without sending any app data.
     */
    suspend fun probe(): AiTaggingProbeResult = try {
        val models = listModels()
        if (models != null) {
            AiTaggingProbeResult.Success(models)
        } else {
            ping()
            AiTaggingProbeResult.Success(emptyList())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: AiTaggingFailure) {
        AiTaggingProbeResult.Failure(e)
    }

    /**
     * Lists the models the endpoint offers. Returns null when the endpoint has no /models route;
     * callers then fall back to a one-token completion.
     */
    suspend fun listModels(): List<String>? = request {
        val response = httpClient.get(endpoint("models")) { authorize() }
        val status = response.status
        val body = response.bodyAsText()
        when {
            status.isSuccess() -> try {
                json.decodeFromString<ModelsResponse>(body).data
                    .map { it.id }
                    .filter { it.isNotBlank() }
                    .sorted()
            } catch (e: Exception) {
                // A 200 that is not a model list: fall back to the completion probe.
                null
            }

            status == HttpStatusCode.Unauthorized || status == HttpStatusCode.Forbidden ->
                throw AiTaggingFailure.Unauthorized

            status.value == 404 || status.value == 405 || status.value == 501 -> null

            status == HttpStatusCode.TooManyRequests -> throw AiTaggingFailure.RateLimited

            status.value >= 500 -> throw AiTaggingFailure.Server(status.value)

            // Some backends reject the route itself. Fall back to a completion probe.
            else -> null
        }
    }

    suspend fun complete(messages: List<ChatMessage>, jsonMode: Boolean): String = request {
        var response = post(
            ChatRequest(
                model = connection.model,
                messages = messages,
                responseFormat = if (jsonMode) ResponseFormat() else null,
            )
        )
        if (jsonMode && response.status == HttpStatusCode.BadRequest.value) {
            // One fallback for backends that reject response_format. Never retried again.
            response = post(
                ChatRequest(
                    model = connection.model,
                    messages = messages,
                )
            )
        }
        extractContent(response)
    }

    /**
     * One-token completion that verifies model and credentials without sending app data.
     */
    suspend fun ping() = request {
        val response = post(
            ChatRequest(
                model = connection.model,
                messages = listOf(ChatMessage(role = "user", content = "ping")),
                temperature = 0.0,
                maxTokens = 1,
            )
        )
        extractContent(response)
        Unit
    }

    private suspend fun post(request: ChatRequest): RawResponse {
        val response = httpClient.post(endpoint("chat", "completions")) {
            authorize()
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(request))
        }
        return RawResponse(response.status.value, response.bodyAsText())
    }

    private fun extractContent(response: RawResponse): String {
        val status = response.status
        return when {
            status in 200..299 -> {
                val parsed = try {
                    json.decodeFromString<ChatResponse>(response.text)
                } catch (e: Exception) {
                    throw AiTaggingFailure.InvalidResponse
                }
                parsed.choices.firstOrNull()?.message?.content?.takeIf { it.isNotBlank() }
                    ?: throw AiTaggingFailure.InvalidResponse
            }

            status == 401 || status == 403 -> throw AiTaggingFailure.Unauthorized

            status == 400 -> throw errorOrBadRequest(response)

            status == 404 -> throw AiTaggingFailure.ModelNotFound(connection.model)

            status == 429 -> throw AiTaggingFailure.RateLimited

            status >= 500 -> throw AiTaggingFailure.Server(status)

            else -> throw AiTaggingFailure.BadRequest(status)
        }
    }

    private fun errorOrBadRequest(response: RawResponse): AiTaggingFailure {
        val error = try {
            json.decodeFromString<ChatResponse>(response.text).error
        } catch (e: Exception) {
            null
        }
        val hint = "${error?.code.orEmpty()} ${error?.type.orEmpty()}".lowercase()
        return if ("model_not_found" in hint || "model not found" in hint) {
            AiTaggingFailure.ModelNotFound(connection.model)
        } else {
            AiTaggingFailure.BadRequest(response.status)
        }
    }

    private fun endpoint(vararg segments: String): String {
        val base = connection.normalizedBaseUrl() ?: throw AiTaggingFailure.NotConfigured
        return buildString {
            append(base)
            for (segment in segments) {
                append('/').append(segment)
            }
        }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.authorize() {
        val key = connection.apiKey?.takeIf { it.isNotBlank() } ?: return
        header(HttpHeaders.Authorization, "Bearer $key")
    }

    private suspend fun <T> request(block: suspend () -> T): T = try {
        block()
    } catch (e: AiTaggingFailure) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpRequestTimeoutException) {
        throw AiTaggingFailure.Timeout
    } catch (e: ConnectTimeoutException) {
        throw AiTaggingFailure.Timeout
    } catch (e: SocketTimeoutException) {
        throw AiTaggingFailure.Timeout
    } catch (e: SSLException) {
        throw AiTaggingFailure.Tls
    } catch (e: IOException) {
        throw AiTaggingFailure.Network
    }

    private data class RawResponse(val status: Int, val text: String)

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 15_000L

        val trustAllTrustManager: X509TrustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>, authType: String) = Unit
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
        }

        val trustAllSocketFactory: SSLSocketFactory by lazy {
            SSLContext.getInstance("TLS")
                .apply { init(null, arrayOf(trustAllTrustManager), SecureRandom()) }
                .socketFactory
        }
    }
}
