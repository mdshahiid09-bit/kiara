package com.flexiblesoftware.kiara.voice

import android.util.Base64
import com.flexiblesoftware.kiara.BuildConfig
import com.flexiblesoftware.kiara.security.DiagnosticLogger
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

enum class LiveConnectionState(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    RECONNECTING("Reconnecting"),
    ERROR("Error")
}

sealed interface GeminiLiveEvent {
    data class AudioOutputPcm24k(val pcmBytes: ByteArray) : GeminiLiveEvent
    data class InputTranscript(val text: String) : GeminiLiveEvent
    data class OutputTranscript(val text: String) : GeminiLiveEvent
    data object Interrupted : GeminiLiveEvent
    data object TurnComplete : GeminiLiveEvent
    data class SessionHandleUpdated(val handle: String) : GeminiLiveEvent
    data class ToolCallRequested(val id: String, val name: String, val argsJson: String) : GeminiLiveEvent
    data class ErrorOccurred(val message: String) : GeminiLiveEvent
}

/**
 * Gemini Live ONLY WebSocket client implementing Google's official BidiGenerateContent protocol.
 * Default requested model: gemini-3.8-live (verified GA in Google AI Studio documentation).
 * Input audio: 16 kHz, 16-bit signed little-endian mono PCM.
 * Output audio: 24 kHz, 16-bit signed little-endian mono PCM.
 */
class GeminiLiveClient {
    companion object {
        const val DEFAULT_MODEL = BuildConfig.DEFAULT_GEMINI_LIVE_MODEL // "gemini-3.8-live"
        const val WS_BASE = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        val SUPPORTED_MODELS = listOf(
            "gemini-3.8-live",
            "gemini-3.8-live-extended-thinking",
            "gemini-2.5-flash-native-audio-preview-12-2025"
        )
        val FEMALE_PREBUILT_VOICES = listOf("Aoede", "Kore", "Leda", "Zephyr", "Despina", "Callirrhoe")
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var resumptionHandle: String? = null

    private val _connectionState = MutableStateFlow(LiveConnectionState.DISCONNECTED)
    val connectionState: StateFlow<LiveConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<GeminiLiveEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<GeminiLiveEvent> = _events.asSharedFlow()

    fun connect(
        apiKey: String,
        modelId: String = DEFAULT_MODEL,
        voiceName: String = "Aoede",
        systemInstruction: String,
        resumeHandle: String? = resumptionHandle
    ) {
        if (apiKey.isBlank()) {
            _connectionState.value = LiveConnectionState.ERROR
            _events.tryEmit(GeminiLiveEvent.ErrorOccurred("Gemini Live API key is not configured. Add it in Settings > Live Voice."))
            return
        }
        disconnect()
        _connectionState.value = LiveConnectionState.CONNECTING
        val url = "$WS_BASE?key=$apiKey"
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                DiagnosticLogger.info("GeminiLive", "WebSocket opened for model=$modelId voice=$voiceName")
                sendSetup(webSocket, modelId, voiceName, systemInstruction, resumeHandle)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                parseServerMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val detail = response?.message ?: t.message ?: "WebSocket failure"
                DiagnosticLogger.error("GeminiLive", "Connection failure: $detail")
                _connectionState.value = LiveConnectionState.ERROR
                _events.tryEmit(GeminiLiveEvent.ErrorOccurred("Gemini Live error: $detail"))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                DiagnosticLogger.info("GeminiLive", "WebSocket closing ($code): $reason")
                _connectionState.value = LiveConnectionState.DISCONNECTED
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _connectionState.value = LiveConnectionState.DISCONNECTED
            }
        })
    }

    private fun sendSetup(
        ws: WebSocket,
        modelId: String,
        voiceName: String,
        systemInstruction: String,
        resumeHandle: String?
    ) {
        val normalizedModel = if (modelId.startsWith("models/")) modelId else "models/$modelId"
        val setupPayload = buildJsonObject {
            put("setup", buildJsonObject {
                put("model", JsonPrimitive(normalizedModel))
                put("generationConfig", buildJsonObject {
                    put("responseModalities", buildJsonArray { add(JsonPrimitive("AUDIO")) })
                    put("speechConfig", buildJsonObject {
                        put("voiceConfig", buildJsonObject {
                            put("prebuiltVoiceConfig", buildJsonObject {
                                put("voiceName", JsonPrimitive(voiceName))
                            })
                        })
                    })
                })
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", JsonPrimitive(systemInstruction)) })
                    })
                })
                put("inputAudioTranscription", buildJsonObject {})
                put("outputAudioTranscription", buildJsonObject {})
                put("sessionResumption", buildJsonObject {
                    if (!resumeHandle.isNullOrBlank()) {
                        put("handle", JsonPrimitive(resumeHandle))
                    }
                })
            })
        }
        ws.send(setupPayload.toString())
    }

    fun sendPcm16kChunk(pcmBytes: ByteArray) {
        val ws = webSocket ?: return
        if (_connectionState.value != LiveConnectionState.CONNECTED) return
        val encoded = Base64.encodeToString(pcmBytes, Base64.NO_WRAP)
        val msg = buildJsonObject {
            put("realtimeInput", buildJsonObject {
                put("audio", buildJsonObject {
                    put("mimeType", JsonPrimitive("audio/pcm;rate=16000"))
                    put("data", JsonPrimitive(encoded))
                })
            })
        }
        ws.send(msg.toString())
    }

    fun sendRealtimeText(text: String) {
        val ws = webSocket ?: return
        if (_connectionState.value != LiveConnectionState.CONNECTED) return
        val msg = buildJsonObject {
            put("realtimeInput", buildJsonObject {
                put("text", JsonPrimitive(text))
            })
        }
        ws.send(msg.toString())
    }

    fun sendToolResponse(callId: String, name: String, resultText: String) {
        val ws = webSocket ?: return
        val msg = buildJsonObject {
            put("toolResponse", buildJsonObject {
                put("functionResponses", buildJsonArray {
                    add(buildJsonObject {
                        put("id", JsonPrimitive(callId))
                        put("name", JsonPrimitive(name))
                        put("response", buildJsonObject {
                            put("result", JsonPrimitive(resultText))
                        })
                    })
                })
            })
        }
        ws.send(msg.toString())
    }

    private fun parseServerMessage(raw: String) {
        runCatching {
            val root = json.parseToJsonElement(raw).jsonObject
            if (root.containsKey("setupComplete")) {
                _connectionState.value = LiveConnectionState.CONNECTED
                DiagnosticLogger.info("GeminiLive", "BidiGenerateContent setupComplete received.")
                return
            }
            root["sessionResumptionUpdate"]?.jsonObject?.get("newHandle")?.jsonPrimitive?.contentOrNull?.let { handle ->
                resumptionHandle = handle
                _events.tryEmit(GeminiLiveEvent.SessionHandleUpdated(handle))
            }
            root["serverContent"]?.jsonObject?.let { sc ->
                if (sc["interrupted"]?.jsonPrimitive?.contentOrNull == "true") {
                    _events.tryEmit(GeminiLiveEvent.Interrupted)
                }
                if (sc["turnComplete"]?.jsonPrimitive?.contentOrNull == "true") {
                    _events.tryEmit(GeminiLiveEvent.TurnComplete)
                }
                sc["inputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull?.let { t ->
                    if (t.isNotBlank()) _events.tryEmit(GeminiLiveEvent.InputTranscript(t))
                }
                sc["outputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull?.let { t ->
                    if (t.isNotBlank()) _events.tryEmit(GeminiLiveEvent.OutputTranscript(t))
                }
                val parts = sc["modelTurn"]?.jsonObject?.get("parts")?.jsonArray
                parts?.forEach { partEl ->
                    val partObj = partEl.jsonObject
                    val inlineData = partObj["inlineData"]?.jsonObject
                    val b64 = inlineData?.get("data")?.jsonPrimitive?.contentOrNull
                    if (!b64.isNullOrBlank()) {
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        _events.tryEmit(GeminiLiveEvent.AudioOutputPcm24k(bytes))
                    }
                }
            }
            root["toolCall"]?.jsonObject?.get("functionCalls")?.jsonArray?.forEach { fc ->
                val obj = fc.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: ""
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val args = (obj["args"] as? JsonObject)?.toString() ?: "{}"
                _events.tryEmit(GeminiLiveEvent.ToolCallRequested(id, name, args))
            }
        }.onFailure {
            DiagnosticLogger.warn("GeminiLive", "Unparsed server frame: ${it.message}")
        }
    }

    fun disconnect() {
        webSocket?.close(1000, "User ended Live Voice session")
        webSocket = null
        _connectionState.value = LiveConnectionState.DISCONNECTED
    }
}
