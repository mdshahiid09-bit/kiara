package com.flexiblesoftware.kiara.ai.chat

import com.flexiblesoftware.kiara.security.DiagnosticLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class OpenAiCompatibleChatClient {
    private val json = Json { ignoreUnknownKeys = true }

    fun validateNotGeminiUrl(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return !lower.contains("generativelanguage.googleapis.com") &&
            !lower.contains("aiplatform.googleapis.com") &&
            !lower.contains("gemini")
    }

    suspend fun testConnection(baseUrl: String, apiKey: String, timeoutSec: Int = 20): Result<List<String>> =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("Base URL is empty."))
            if (!validateNotGeminiUrl(baseUrl)) {
                return@withContext Result.failure(IllegalArgumentException("Google Gemini is strictly excluded from Chat AI providers. Configure Gemini in Live Voice only."))
            }
            if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("API key is empty."))

            runCatching {
                val client = OkHttpClient.Builder()
                    .connectTimeout(timeoutSec.toLong(), TimeUnit.SECONDS)
                    .readTimeout(timeoutSec.toLong(), TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/models")
                    .header("Authorization", "Bearer $apiKey")
                    .header("HTTP-Referer", "https://github.com/mdshahiid09-bit/kiara")
                    .header("X-Title", "KIARA Android")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}: ${bodyStr.take(200)}")
                    }
                    val root = json.parseToJsonElement(bodyStr).jsonObject
                    val data = root["data"]?.jsonArray ?: JsonArray(emptyList())
                    val models = data.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }.sorted()
                    DiagnosticLogger.info("ChatClient", "Connection verified (${models.size} models listed).")
                    models
                }
            }.onFailure {
                DiagnosticLogger.error("ChatClient", "Connection test failed: ${it.message}")
            }
        }

    fun streamChat(
        providerLabel: String,
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatPayloadMessage>,
        temperature: Float = 0.7f,
        timeoutSec: Int = 45
    ): Flow<ChatStreamEvent> = flow {
        if (baseUrl.isBlank() || model.isBlank() || apiKey.isBlank()) {
            emit(ChatStreamEvent.Error("Chat provider '$providerLabel' is missing Base URL, Model, or API key. Configure it in Settings > AI Providers."))
            return@flow
        }
        if (!validateNotGeminiUrl(baseUrl)) {
            emit(ChatStreamEvent.Error("Google Gemini is strictly excluded from Chat AI. Use Groq, OpenRouter, or a non-Gemini OpenAI-compatible API."))
            return@flow
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(timeoutSec.toLong(), TimeUnit.SECONDS)
            .readTimeout(timeoutSec.toLong(), TimeUnit.SECONDS)
            .build()

        val payload = buildJsonObject {
            put("model", JsonPrimitive(model))
            put("temperature", JsonPrimitive(temperature.toDouble()))
            put("stream", JsonPrimitive(true))
            put("messages", buildJsonArray {
                for (msg in messages) {
                    add(buildJsonObject {
                        put("role", JsonPrimitive(msg.role))
                        if (msg.base64ImageJpeg != null) {
                            put("content", buildJsonArray {
                                add(buildJsonObject {
                                    put("type", JsonPrimitive("text"))
                                    put("text", JsonPrimitive(msg.content))
                                })
                                add(buildJsonObject {
                                    put("type", JsonPrimitive("image_url"))
                                    put("image_url", buildJsonObject {
                                        put("url", JsonPrimitive("data:image/jpeg;base64,${msg.base64ImageJpeg}"))
                                    })
                                })
                            })
                        } else {
                            put("content", JsonPrimitive(msg.content))
                        }
                    })
                }
            })
        }

        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .header("HTTP-Referer", "https://github.com/mdshahiid09-bit/kiara")
            .header("X-Title", "KIARA Android")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val acc = StringBuilder()
        try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty().take(300)
                    DiagnosticLogger.error("ChatClient", "HTTP ${resp.code} from $providerLabel: $errBody")
                    emit(ChatStreamEvent.Error("$providerLabel returned HTTP ${resp.code}: $errBody"))
                    return@flow
                }
                val stream = resp.body?.byteStream() ?: run {
                    emit(ChatStreamEvent.Error("Empty response stream from $providerLabel."))
                    return@flow
                }
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    while (currentCoroutineContext().isActive) {
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        if (data.isBlank()) continue
                        runCatching {
                            val obj = json.parseToJsonElement(data).jsonObject
                            val choices = obj["choices"]?.jsonArray ?: return@runCatching
                            val delta = choices.firstOrNull()?.jsonObject?.get("delta")?.jsonObject
                            val token = delta?.get("content")?.jsonPrimitive?.contentOrNull
                            if (!token.isNullOrEmpty()) {
                                acc.append(token)
                                emit(ChatStreamEvent.Token(token))
                            }
                        }
                    }
                }
            }
            emit(ChatStreamEvent.Completed(acc.toString(), "$providerLabel / $model"))
        } catch (e: Exception) {
            DiagnosticLogger.error("ChatClient", "Stream error ($providerLabel): ${e.message}")
            emit(ChatStreamEvent.Error("Connection failed ($providerLabel): ${e.message ?: "Unknown network error"}"))
        }
    }.flowOn(Dispatchers.IO)
}
