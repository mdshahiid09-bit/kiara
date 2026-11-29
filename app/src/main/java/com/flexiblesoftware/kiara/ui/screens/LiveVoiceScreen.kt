package com.flexiblesoftware.kiara.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.domain.persona.SystemPromptBuilder
import com.flexiblesoftware.kiara.ui.theme.KiaraOrb
import com.flexiblesoftware.kiara.ui.theme.KiaraPalette
import com.flexiblesoftware.kiara.ui.theme.OrbState
import com.flexiblesoftware.kiara.voice.LiveConnectionState
import kotlinx.coroutines.launch

@Composable
fun LiveVoiceScreen(
    container: KiaraAppContainer,
    settings: KiaraSettingsState,
    onMinimizeToHome: () -> Unit,
    onOpenLiveSettings: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val state by container.liveVoiceController.state.collectAsState()
    val hasKey = container.secrets.getGeminiLiveApiKey().isNotBlank()

    val orbState = when {
        state.lastError != null || state.connectionState == LiveConnectionState.ERROR -> OrbState.ERROR
        state.isKiaraSpeaking -> OrbState.SPEAKING
        state.audio.isActuallyCapturing -> OrbState.LISTENING
        state.connectionState == LiveConnectionState.CONNECTING -> OrbState.PROCESSING
        else -> OrbState.IDLE
    }

    val mins = state.durationSeconds / 60
    val secs = state.durationSeconds % 60
    val durationLabel = "%02d:%02d".format(mins, secs)

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${settings.assistantName} Live Voice (In-App AI Call)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Gemini Live • ${settings.geminiLiveModel} • Voice: ${settings.geminiLiveVoice}",
                style = MaterialTheme.typography.labelSmall,
                color = KiaraPalette.Cyan
            )
            Text(
                "${state.connectionState.label} • $durationLabel • Output: ${state.audio.activeOutputDevice}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            KiaraOrb(
                state = orbState,
                size = 190.dp,
                audioAmplitude = state.audio.realAmplitude,
                reducedMotion = settings.reducedMotion,
                lowEffectsMode = settings.lowEffectsMode
            )

            // Real audio-synchronized waveform (flat when mic is not actively capturing)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(36.dp)
            ) {
                val amp = if (state.audio.isActuallyCapturing) state.audio.realAmplitude else 0f
                val factors = listOf(0.4f, 0.7f, 1.0f, 0.85f, 1.0f, 0.7f, 0.4f)
                factors.forEach { f ->
                    val barHeight = (6f + (amp * 28f * f)).dp
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(barHeight)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (state.audio.isActuallyCapturing) KiaraPalette.Cyan else KiaraPalette.Border)
                    )
                }
            }

            Text(
                text = when {
                    state.audio.isMuted -> "Microphone Muted (Capture Paused)"
                    state.audio.isActuallyCapturing -> "Microphone Active (16 kHz PCM Streaming)"
                    else -> "Microphone Off"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (state.audio.isActuallyCapturing) KiaraPalette.Success else MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (settings.liveVoiceSubtitles && (state.userSubtitle.isNotBlank() || state.kiaraSubtitle.isNotBlank())) {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.userSubtitle.isNotBlank()) Text("You: ${state.userSubtitle}", style = MaterialTheme.typography.bodyMedium)
                        if (state.kiaraSubtitle.isNotBlank()) Text("${settings.assistantName}: ${state.kiaraSubtitle}", style = MaterialTheme.typography.bodyMedium, color = KiaraPalette.Cyan)
                    }
                }
            }

            state.lastError?.let {
                Text(it, color = KiaraPalette.Error, style = MaterialTheme.typography.bodyMedium)
            }
            if (!hasKey) {
                OutlinedButton(onClick = onOpenLiveSettings) { Text("Configure Gemini Live API Key") }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (state.isInCall) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = { container.liveVoiceController.toggleMute() }) {
                        Icon(if (state.audio.isMuted) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = "Toggle Mute")
                    }
                    FilledTonalIconButton(onClick = { container.liveVoiceController.toggleSpeaker() }) {
                        Icon(if (state.audio.isSpeakerphoneOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff, contentDescription = "Toggle Speaker")
                    }
                    FilledTonalIconButton(onClick = { container.liveVoiceController.interruptKiara() }) {
                        Icon(Icons.Default.GraphicEq, contentDescription = "Interrupt KIARA")
                    }
                    FilledTonalIconButton(onClick = {
                        container.liveVoiceController.setMinimized(true)
                        onMinimizeToHome()
                    }) {
                        Icon(Icons.Default.Minimize, contentDescription = "Minimize Call")
                    }
                }
                Button(
                    onClick = { container.liveVoiceController.endCall() },
                    colors = ButtonDefaults.buttonColors(containerColor = KiaraPalette.Error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("End Live Voice Call")
                }
            } else {
                Button(
                    onClick = {
                        scope.launch {
                            val profile = container.db.profileMemoryDao().getProfileOnce()
                            val memories = container.db.profileMemoryDao().getMemoriesOnce()
                            val sys = SystemPromptBuilder.build(settings, profile, memories)
                            container.liveVoiceController.startCall(
                                apiKey = container.secrets.getGeminiLiveApiKey(),
                                modelId = settings.geminiLiveModel,
                                voiceName = settings.geminiLiveVoice,
                                systemInstruction = sys
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start Gemini Live Call")
                }
            }
        }
    }
}
