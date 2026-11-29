package com.flexiblesoftware.kiara.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenSearchDesktop
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.domain.persona.PersonaCatalog
import com.flexiblesoftware.kiara.ui.theme.KiaraOrb
import com.flexiblesoftware.kiara.ui.theme.KiaraPalette
import com.flexiblesoftware.kiara.ui.theme.OrbState
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    container: KiaraAppContainer,
    settings: KiaraSettingsState,
    onNavigate: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val profile by container.db.profileMemoryDao().observeProfile().collectAsState(initial = emptyList())
    val conversations by container.db.chatDao().observeConversations().collectAsState(initial = emptyList())
    val tasks by container.db.productivityDao().observeTasks().collectAsState(initial = emptyList())
    val callState by container.liveVoiceController.state.collectAsState()

    var commandText by remember { mutableStateOf("") }
    var commandOutput by remember { mutableStateOf<String?>(null) }
    var pendingConfirmCommand by remember { mutableStateOf<String?>(null) }

    val preferredName = profile.firstOrNull { it.fieldKey == "preferred_name" }?.value?.takeIf { it.isNotBlank() }
    val greeting = if (preferredName != null) "Hello, $preferredName" else "Hello from ${settings.assistantName}"
    val activePersona = remember(settings.activePersonaId) { PersonaCatalog.findById(settings.activePersonaId) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (callState.isInCall && callState.isMinimized) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = KiaraPalette.SurfaceElevated)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Live Voice Active • ${callState.connectionState.label}", color = KiaraPalette.Cyan)
                    Button(onClick = {
                        container.liveVoiceController.setMinimized(false)
                        onNavigate("live_voice")
                    }) { Text("Restore Call") }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KiaraOrb(
                state = if (callState.isInCall) OrbState.LISTENING else OrbState.IDLE,
                size = settings.orbSizeDp.dp,
                audioAmplitude = callState.audio.realAmplitude,
                glowIntensity = settings.orbGlowIntensity,
                reducedMotion = settings.reducedMotion || settings.batterySaverMode,
                lowEffectsMode = settings.lowEffectsMode || settings.batterySaverMode
            )
            Text(greeting, style = MaterialTheme.typography.headlineMedium)
            Text(
                "${activePersona.name} • ${settings.conversationLanguage} (${settings.conversationLangCode})",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Universal Natural-Language Command Bar
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Universal Command Engine", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    placeholder = { Text("Try: 'brightness 40%', 'flashlight on', 'open YouTube'") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = {
                            if (commandText.isNotBlank()) {
                                val cmd = commandText
                                scope.launch {
                                    val res = container.commandEngine.interpretAndExecute(cmd, confirmed = false)
                                    if (res.requiresUserConfirmation) {
                                        pendingConfirmCommand = cmd
                                    } else {
                                        commandOutput = res.verifiedOutput
                                        commandText = ""
                                    }
                                }
                            }
                        }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Execute command")
                        }
                    }
                )
                commandOutput?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = KiaraPalette.Cyan)
                }
            }
        }

        if (settings.showQuickActionsOnHome) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(onClick = { onNavigate("live_voice") }, label = { Text("Live Call") }, leadingIcon = { Icon(Icons.Default.Call, null) })
                AssistChip(onClick = { onNavigate("chat") }, label = { Text("Chat") }, leadingIcon = { Icon(Icons.Default.Chat, null) })
                AssistChip(onClick = { onNavigate("screen_assistant") }, label = { Text("Screen Scan") }, leadingIcon = { Icon(Icons.Default.ScreenSearchDesktop, null) })
                AssistChip(onClick = { onNavigate("event_triggers") }, label = { Text("Event Triggers") }, leadingIcon = { Icon(Icons.Default.Bolt, null) })
                AssistChip(onClick = { onNavigate("persona_studio") }, label = { Text("100 Personas") }, leadingIcon = { Icon(Icons.Default.AutoAwesome, null) })
                AssistChip(onClick = { onNavigate("customization_studio") }, label = { Text("12 Studios") }, leadingIcon = { Icon(Icons.Default.Palette, null) })
                AssistChip(onClick = { onNavigate("universal_search") }, label = { Text("Search All") }, leadingIcon = { Icon(Icons.Default.Search, null) })
            }
        }

        // Provider Status Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("AI Subsystems Status", style = MaterialTheme.typography.titleMedium)
                val chatHasKey = container.secrets.getChatApiKey(settings.activeChatProviderId).isNotBlank()
                val liveHasKey = container.secrets.getGeminiLiveApiKey().isNotBlank()
                Text(
                    "Chat AI: ${settings.activeChatProviderId.uppercase()} (${if (chatHasKey) "Key Saved" else "Key Missing"})",
                    color = if (chatHasKey) KiaraPalette.Success else KiaraPalette.Warning,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Live Voice: Gemini Live (${settings.geminiLiveModel}) • ${if (liveHasKey) "Key Saved" else "Key Missing"}",
                    color = if (liveHasKey) KiaraPalette.Success else KiaraPalette.Warning,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        if (settings.showRecentChatsOnHome && conversations.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recent Conversations", style = MaterialTheme.typography.titleMedium)
                    conversations.take(3).forEach { c ->
                        TextButton(onClick = { onNavigate("chat") }) {
                            Text("${c.title} (${c.providerId})")
                        }
                    }
                }
            }
        }

        if (settings.showActiveTasksOnHome) {
            val pending = tasks.filter { !it.completed }.take(3)
            if (pending.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Active Tasks (${pending.size})", style = MaterialTheme.typography.titleMedium)
                        pending.forEach { t ->
                            Text("• ${t.title} [${t.priority}]", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    pendingConfirmCommand?.let { cmd ->
        AlertDialog(
            onDismissRequest = { pendingConfirmCommand = null },
            title = { Text("Confirm Sensitive Action") },
            text = { Text("Allow KIARA to execute: '$cmd'?") },
            confirmButton = {
                Button(onClick = {
                    pendingConfirmCommand = null
                    scope.launch {
                        val res = container.commandEngine.interpretAndExecute(cmd, confirmed = true)
                        commandOutput = res.verifiedOutput
                        commandText = ""
                    }
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmCommand = null }) { Text("Cancel") }
            }
        )
    }
}
