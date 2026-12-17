package com.assignmentplanner.agent.llm

import com.assignmentplanner.agent.AgentError
import com.assignmentplanner.agent.AgentException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// Test seam: the agent loop depends on this interface, so tests can use a fake LLM.
interface LlmClient {
    suspend fun generate(request: GenerateContentRequest): GenerateContentResponse
}

// Check Google AI Studio for the models your key can use.
const val DEFAULT_GEMINI_MODEL = "gemini-flash-lite-latest"
const val FALLBACK_GEMINI_MODEL = "gemini-3.5-flash-lite"
val DEFAULT_GEMINI_MODELS = listOf(DEFAULT_GEMINI_MODEL, FALLBACK_GEMINI_MODEL)

class GeminiClient(
    private val apiKey: String,
    private val models: List<String> = DEFAULT_GEMINI_MODELS, // tried in order
    private val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta",
    private val retryDelayMs: Long = 2_000,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)   // the default (10s) is too short for a thinking model
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()
) : LlmClient {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun generate(request: GenerateContentRequest): GenerateContentResponse {
        if (apiKey.isBlank()) {
            throw AgentException(AgentError.INVALID_API_KEY, "GEMINI_API_KEY is missing in local.properties")
        }
        var firstError: AgentException? = null
        for (model in models) {
            try {
                return generateWithRetry(model, request)
            } catch (e: AgentException) {
                val first = firstError ?: e
                firstError = first
                // Only an overloaded or slow server is worth trying the next model for.
                if (e.error != AgentError.NETWORK && e.error != AgentError.TIMEOUT) throw first
            }
        }
        throw firstError ?: AgentException(AgentError.UNKNOWN, "No Gemini model is configured")
    }

    /** Retries the same model when the server is busy (5xx) or the connection drops. */
    private suspend fun generateWithRetry(model: String, request: GenerateContentRequest): GenerateContentResponse {
        var attempt = 1
        while (true) {
            try {
                return send(model, request)
            } catch (e: AgentException) {
                if (e.error != AgentError.NETWORK || attempt >= MAX_ATTEMPTS) throw e
                delay(retryDelayMs * attempt)
                attempt++
            }
        }
    }

    private suspend fun send(model: String, request: GenerateContentRequest): GenerateContentResponse {
        val httpRequest = Request.Builder()
            .url("$baseUrl/models/$model:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(json.encodeToString(request).toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            http.newCall(httpRequest).await().use { response ->
                val body = withContext(Dispatchers.IO) { response.body?.string().orEmpty() }
                when {
                    response.isSuccessful -> parse(body)
                    response.code == 429 -> throw AgentException(AgentError.RATE_LIMIT, "Rate limit reached")
                    response.code == 401 || response.code == 403 ||
                            (response.code == 400 && body.contains("API key", ignoreCase = true)) ->
                        throw AgentException(AgentError.INVALID_API_KEY, "Invalid API key")
                    response.code >= 500 -> throw AgentException(AgentError.NETWORK, "Server error ${response.code}")
                    else -> throw AgentException(AgentError.UNKNOWN, "HTTP ${response.code}: $body")
                }
            }
        } catch (e: SocketTimeoutException) {
            throw AgentException(AgentError.TIMEOUT, "Request timed out", e)
        } catch (e: IOException) {
            throw AgentException(AgentError.NETWORK, "Network error", e)
        }
    }

    private fun parse(body: String): GenerateContentResponse = try {
        json.decodeFromString<GenerateContentResponse>(body)
    } catch (e: SerializationException) {
        throw AgentException(AgentError.BAD_MODEL_RESPONSE, "Could not parse model response", e)
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }
        override fun onResponse(call: Call, response: Response) {
            cont.resume(response)
        }
    })
}