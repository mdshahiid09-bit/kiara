package com.flexiblesoftware.kiara.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.BuildConfig
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.ai.chat.ChatProviderType
import com.flexiblesoftware.kiara.automation.KiaraAccessibilityService
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.security.DiagnosticLogger
import com.flexiblesoftware.kiara.ui.theme.KiaraPalette
import com.flexiblesoftware.kiara.voice.GeminiLiveClient
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(container: KiaraAppContainer, settings: KiaraSettingsState, onNavigate: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val updateState by container.updateManager.state.collectAsState()
    val downloads by container.db.automationDao().observeDownloads().collectAsState(initial = emptyList())
    val logs by DiagnosticLogger.logs.collectAsState()
    val a11yRunning by KiaraAccessibilityService.isRunning.collectAsState()

    var assistantName by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
    var groqKey by remember { mutableStateOf(container.secrets.getChatApiKey("groq")) }
    var openRouterKey by remember { mutableStateOf(container.secrets.getChatApiKey("openrouter")) }
    var customUrl by remember(settings.customBaseUrl) { mutableStateOf(settings.customBaseUrl) }
    var customModel by remember(settings.customModel) { mutableStateOf(settings.customModel) }
    var customKey by remember { mutableStateOf(container.secrets.getChatApiKey("custom")) }
    var geminiLiveKey by remember { mutableStateOf(container.secrets.getGeminiLiveApiKey()) }
    var geminiModel by remember(settings.geminiLiveModel) { mutableStateOf(settings.geminiLiveModel) }
    var wakeKey by remember { mutableStateOf(container.secrets.getWakeWordAccessKey()) }
    var pinInput by remember { mutableStateOf("") }
    var ghOwner by remember(settings.githubOwner) { mutableStateOf(settings.githubOwner) }
    var ghRepo by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("KIARA Settings & Control Centres", style = MaterialTheme.typography.headlineMedium)
        statusMsg?.let { Text(it, color = KiaraPalette.Cyan, style = MaterialTheme.typography.bodyMedium) }

        // 1. General & Assistant Identity
        SettingsCard("General & Identity") {
            OutlinedTextField(value = assistantName, onValueChange = { assistantName = it }, label = { Text("Assistant Display Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { scope.launch { container.prefs.update { it.copy(assistantName = assistantName.ifBlank { "KIARA" }) }; statusMsg = "Assistant name updated." } }) { Text("Save Name") }
                OutlinedButton(onClick = { assistantName = "KIARA"; scope.launch { container.prefs.update { it.copy(assistantName = "KIARA") } } }) { Text("Reset to KIARA") }
            }
        }

        // 2. Conversation Language (UI always stays English)
        SettingsCard("Conversation Language (UI stays English)") {
            val langs = listOf("Hinglish" to "hi-en", "Hindi" to "hi-IN", "English" to "en-US", "Urdu" to "ur-PK", "Spanish" to "es-ES")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(langs) { (lbl, code) ->
                    FilterChip(
                        selected = settings.conversationLangCode == code,
                        onClick = { scope.launch { container.prefs.update { it.copy(conversationLanguage = lbl, conversationLangCode = code) }; statusMsg = "Conversation language set to $lbl ($code)." } },
                        label = { Text("$lbl ($code)") }
                    )
                }
            }
        }

        // 3. Chat AI Providers (Groq, OpenRouter, Custom — Strictly No Gemini)
        SettingsCard("Chat AI Providers (Gemini Excluded)") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ChatProviderType.entries) { p ->
                    FilterChip(
                        selected = settings.activeChatProviderId == p.id,
                        onClick = { scope.launch { container.prefs.update { it.copy(activeChatProviderId = p.id) } } },
                        label = { Text(p.displayName) }
                    )
                }
            }
            OutlinedTextField(value = groqKey, onValueChange = { groqKey = it }, label = { Text("Groq API Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = openRouterKey, onValueChange = { openRouterKey = it }, label = { Text("OpenRouter API Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = customUrl, onValueChange = { customUrl = it }, label = { Text("Custom OpenAI-Compatible Base URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = customModel, onValueChange = { customModel = it }, label = { Text("Custom Model ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = customKey, onValueChange = { customKey = it }, label = { Text("Custom Provider API Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (groqKey.isNotBlank()) container.secrets.saveChatApiKey("groq", groqKey)
                    if (openRouterKey.isNotBlank()) container.secrets.saveChatApiKey("openrouter", openRouterKey)
                    if (customKey.isNotBlank()) container.secrets.saveChatApiKey("custom", customKey)
                    scope.launch { container.prefs.update { it.copy(customBaseUrl = customUrl.trim(), customModel = customModel.trim()) } }
                    statusMsg = "Chat provider credentials encrypted and saved."
                }) { Text("Save Chat Keys") }
                OutlinedButton(onClick = {
                    scope.launch {
                        val p = ChatProviderType.fromId(settings.activeChatProviderId)
                        val url = if (p == ChatProviderType.CUSTOM) customUrl else p.defaultBaseUrl
                        val key = container.secrets.getChatApiKey(p.id)
                        val res = container.chatClient.testConnection(url, key)
                        statusMsg = res.fold(
                            onSuccess = { "${p.displayName} connected (${it.size} models available)." },
                            onFailure = { "Test failed: ${it.message}" }
                        )
                    }
                }) { Text("Test Connection") }
            }
        }

        // 4. Gemini Live Voice Configuration (Separate Subsystem)
        SettingsCard("Gemini Live Voice (Separate BYOK)") {
            Text("Protocol: BidiGenerateContent • Audio: 16kHz PCM in / 24kHz PCM out", style = MaterialTheme.typography.labelSmall, color = KiaraPalette.Cyan)
            OutlinedTextField(value = geminiLiveKey, onValueChange = { geminiLiveKey = it }, label = { Text("Gemini Live API Key (Encrypted)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = geminiModel, onValueChange = { geminiModel = it }, label = { Text("Gemini Live Model ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(GeminiLiveClient.FEMALE_PREBUILT_VOICES) { v ->
                    FilterChip(selected = settings.geminiLiveVoice == v, onClick = { scope.launch { container.prefs.update { it.copy(geminiLiveVoice = v) } } }, label = { Text(v) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (geminiLiveKey.isNotBlank()) container.secrets.saveGeminiLiveApiKey(geminiLiveKey)
                    scope.launch { container.prefs.update { it.copy(geminiLiveModel = geminiModel.trim().ifBlank { GeminiLiveClient.DEFAULT_MODEL }) } }
                    statusMsg = "Gemini Live configuration saved."
                }) { Text("Save Live Voice") }
                OutlinedButton(onClick = {
                    geminiModel = GeminiLiveClient.DEFAULT_MODEL
                    scope.launch { container.prefs.update { it.copy(geminiLiveModel = GeminiLiveClient.DEFAULT_MODEL) } }
                    statusMsg = "Reset to requested default: ${GeminiLiveClient.DEFAULT_MODEL}."
                }) { Text("Reset Default") }
            }
        }

        // 5. Optional Wake Word (Disabled by default)
        SettingsCard("Wake Word (Optional • Default OFF)") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enable Optional Wake Word")
                    Text("Background mic listening is subject to Android 14+ foreground-service & battery restrictions.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = settings.wakeWordEnabled, onCheckedChange = { v -> scope.launch { container.prefs.update { it.copy(wakeWordEnabled = v) } } })
            }
            OutlinedTextField(value = wakeKey, onValueChange = { wakeKey = it }, label = { Text("Optional Wake-Word Engine Access Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(onClick = { container.secrets.saveWakeWordAccessKey(wakeKey); statusMsg = "Wake-word key saved securely." }) { Text("Save Wake-Word Key") }
        }

        // 6. Privacy, App Lock & Safety Signals
        SettingsCard("Privacy, App Lock & Safety Signals") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Require Confirmation for Sensitive Actions")
                Switch(checked = settings.confirmSensitiveActions, onCheckedChange = { v -> scope.launch { container.prefs.update { it.copy(confirmSensitiveActions = v) } } })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Enable KIARA App Lock (PIN / Biometric)")
                Switch(checked = settings.appLockEnabled, onCheckedChange = { v -> scope.launch { container.prefs.update { it.copy(appLockEnabled = v) } } })
            }
            OutlinedTextField(value = pinInput, onValueChange = { pinInput = it }, label = { Text("Set/Update 4+ Digit App Lock PIN") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(onClick = {
                if (pinInput.length >= 4) {
                    container.secrets.setAppLockPin(pinInput)
                    pinInput = ""
                    statusMsg = "App Lock PIN saved (SHA-256 hashed)."
                } else statusMsg = "PIN must be at least 4 digits."
            }) { Text("Save PIN") }

            val signals = remember(a11yRunning, settings.appLockEnabled) {
                container.safetyAudit.runAudit(a11yRunning, settings.appLockEnabled)
            }
            signals.forEach { s ->
                Text("• [${s.risk.label}] ${s.title}: ${s.evidence}", style = MaterialTheme.typography.bodyMedium)
            }
        }

        // 7. GitHub Releases & Download Manager
        SettingsCard("GitHub Releases Updates & Download Manager") {
            OutlinedTextField(value = ghOwner, onValueChange = { ghOwner = it }, label = { Text("GitHub Owner") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = ghRepo, onValueChange = { ghRepo = it }, label = { Text("GitHub Repository") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    scope.launch {
                        container.prefs.update { it.copy(githubOwner = ghOwner.trim(), githubRepo = ghRepo.trim()) }
                        container.updateManager.checkForUpdates(ghOwner.trim(), ghRepo.trim())
                    }
                }) { Text("Check Updates Now") }
                OutlinedButton(onClick = {
                    val removed = container.updateManager.clearObsoleteApks()
                    statusMsg = "Cleared $removed cached APK file(s)."
                }) { Text("Clear APK Cache") }
            }
            Text("Status: ${updateState.statusMessage}", style = MaterialTheme.typography.bodyMedium, color = KiaraPalette.Cyan)
            if (downloads.isNotEmpty()) {
                Text("Download History (${downloads.size}):", style = MaterialTheme.typography.labelLarge)
                downloads.take(3).forEach { d -> Text("• v${d.versionName} (${d.status})", style = MaterialTheme.typography.labelSmall) }
            }
        }

        // 8. Backup, Diagnostics & About
        SettingsCard("Backup, Health Diagnostics & About") {
            Text("KIARA v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}) • ${BuildConfig.APPLICATION_ID}", style = MaterialTheme.typography.bodyMedium)
            Text(container.phoneControl.getBatteryAndStorageSummary(), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    scope.launch {
                        val exported = container.prefs.exportJson()
                        clipboard.setText(AnnotatedString(exported))
                        statusMsg = "Settings backup JSON copied (API secrets excluded)."
                    }
                }) { Text("Export Settings JSON") }
                OutlinedButton(onClick = {
                    clipboard.setText(AnnotatedString(DiagnosticLogger.exportRedactedReport()))
                    statusMsg = "Redacted diagnostic report (${logs.size} lines) copied."
                }) { Text("Copy Redacted Logs") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onNavigate("customization_studio") }) { Text("12 Studios") }
                OutlinedButton(onClick = { onNavigate("event_triggers") }) { Text("Event Triggers") }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
