package com.flexiblesoftware.kiara.voice

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.flexiblesoftware.kiara.security.DiagnosticLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LiveCallUiState(
    val isInCall: Boolean = false,
    val isMinimized: Boolean = false,
    val connectionState: LiveConnectionState = LiveConnectionState.DISCONNECTED,
    val durationSeconds: Long = 0,
    val userSubtitle: String = "",
    val kiaraSubtitle: String = "",
    val isKiaraSpeaking: Boolean = false,
    val audio: AudioSessionSnapshot = AudioSessionSnapshot(),
    val lastError: String? = null
)

class LiveVoiceController(
    private val context: Context,
    val geminiClient: GeminiLiveClient,
    val audioManager: AudioSessionManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var timerJob: Job? = null

    private val _state = MutableStateFlow(LiveCallUiState())
    val state: StateFlow<LiveCallUiState> = _state.asStateFlow()

    init {
        scope.launch {
            geminiClient.connectionState.collect { cs ->
                _state.value = _state.value.copy(connectionState = cs)
                LiveVoiceForegroundService.refreshNotification(context, _state.value)
            }
        }
        scope.launch {
            audioManager.snapshot.collect { snap ->
                _state.value = _state.value.copy(audio = snap)
                LiveVoiceForegroundService.refreshNotification(context, _state.value)
            }
        }
        scope.launch {
            geminiClient.events.collect { event ->
                when (event) {
                    is GeminiLiveEvent.AudioOutputPcm24k -> {
                        _state.value = _state.value.copy(isKiaraSpeaking = true)
                        audioManager.playPcm24k(event.pcmBytes)
                    }
                    is GeminiLiveEvent.InputTranscript -> {
                        _state.value = _state.value.copy(userSubtitle = event.text)
                    }
                    is GeminiLiveEvent.OutputTranscript -> {
                        _state.value = _state.value.copy(kiaraSubtitle = event.text)
                    }
                    GeminiLiveEvent.Interrupted -> {
                        audioManager.flushPlaybackForBargeIn()
                        _state.value = _state.value.copy(isKiaraSpeaking = false)
                    }
                    GeminiLiveEvent.TurnComplete -> {
                        _state.value = _state.value.copy(isKiaraSpeaking = false)
                    }
                    is GeminiLiveEvent.ErrorOccurred -> {
                        _state.value = _state.value.copy(lastError = event.message)
                    }
                    else -> Unit
                }
            }
        }
    }

    fun startCall(apiKey: String, modelId: String, voiceName: String, systemInstruction: String) {
        if (apiKey.isBlank()) {
            _state.value = _state.value.copy(lastError = "Configure your Gemini Live API key in Settings > Live Voice first.")
            return
        }
        _state.value = _state.value.copy(isInCall = true, isMinimized = false, durationSeconds = 0, lastError = null)
        runCatching {
            val svcIntent = Intent(context, LiveVoiceForegroundService::class.java)
            ContextCompat.startForegroundService(context, svcIntent)
        }.onFailure {
            DiagnosticLogger.warn("LiveCall", "Foreground service launch notice: ${it.message}")
        }

        geminiClient.connect(apiKey, modelId, voiceName, systemInstruction)
        scope.launch {
            val res = audioManager.startSession { pcm16k ->
                geminiClient.sendPcm16kChunk(pcm16k)
            }
            if (res.isFailure) {
                _state.value = _state.value.copy(lastError = res.exceptionOrNull()?.message)
            }
        }
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _state.value.isInCall) {
                delay(1000)
                _state.value = _state.value.copy(durationSeconds = _state.value.durationSeconds + 1)
                LiveVoiceForegroundService.refreshNotification(context, _state.value)
            }
        }
    }

    fun toggleMute() {
        audioManager.setMuted(!_state.value.audio.isMuted)
    }

    fun toggleSpeaker() {
        audioManager.setSpeakerphone(!_state.value.audio.isSpeakerphoneOn)
    }

    fun interruptKiara() {
        audioManager.flushPlaybackForBargeIn()
        _state.value = _state.value.copy(isKiaraSpeaking = false)
    }

    fun setMinimized(minimized: Boolean) {
        _state.value = _state.value.copy(isMinimized = minimized)
    }

    fun endCall() {
        timerJob?.cancel()
        timerJob = null
        geminiClient.disconnect()
        scope.launch { audioManager.stopSession() }
        _state.value = LiveCallUiState()
        context.stopService(Intent(context, LiveVoiceForegroundService::class.java))
    }
}
