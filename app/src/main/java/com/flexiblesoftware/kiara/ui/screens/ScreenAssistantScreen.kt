package com.flexiblesoftware.kiara.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.ai.chat.ChatPayloadMessage
import com.flexiblesoftware.kiara.ai.chat.ChatProviderType
import com.flexiblesoftware.kiara.ai.chat.ChatStreamEvent
import com.flexiblesoftware.kiara.automation.FloatingAssistantService
import com.flexiblesoftware.kiara.automation.KiaraAccessibilityService
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.domain.persona.SystemPromptBuilder
import com.flexiblesoftware.kiara.ui.theme.KiaraPalette
import kotlinx.coroutines.launch

@Composable
fun ScreenAssistantScreen(container: KiaraAppContainer, settings: KiaraSettingsState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val a11yRunning by KiaraAccessibilityService.isRunning.collectAsState()
    val lastSnapshot by KiaraAccessibilityService.lastSnapshot.collectAsState()
    val logs by KiaraAccessibilityService.activityLog.collectAsState()

    var aiAnalysis by remember { mutableStateOf("") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var tapTarget by remember { mutableStateOf("") }
    var typeText by remember { mutableStateOf("") }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Screen Analysis & Touch Control", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Professional screen inspection, instant AI contextual replies, and precision touch automation with automatic banking/OTP guardrails.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Accessibility Service: ${if (a11yRunning) "RUNNING" else "DISABLED"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (a11yRunning) KiaraPalette.Success else KiaraPalette.Warning
                )
                Text("Android requires manual user activation in Accessibility Settings. KIARA automatically pauses on password, UPI PIN, and banking screens.", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { container.phoneControl.openSystemPanel("accessibility") }) {
                        Text("Open Accessibility Settings")
                    }
                }
            }
        }

        // Floating Mini-Orb Overlay Toggle
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Floating Screen Assistant Overlay", style = MaterialTheme.typography.titleMedium)
                    Text("1-tap Scan & Instant Reply over other apps", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.floatingOrbEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !Settings.canDrawOverlays(context)) {
                            val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            context.startActivity(i)
                            actionFeedback = "Grant 'Display over other apps' permission, then toggle again."
                        } else {
                            scope.launch { container.prefs.update { it.copy(floatingOrbEnabled = enabled) } }
                            val svc = Intent(context, FloatingAssistantService::class.java)
                            if (enabled) context.startService(svc) else context.stopService(svc)
                        }
                    }
                )
            }
        }

        // Instant Screen Analysis + AI Reply
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Instant Screen Analysis & Reply", style = MaterialTheme.typography.titleMedium)
                Button(
                    enabled = !isAnalyzing,
                    onClick = {
                        scope.launch {
                            val svc = KiaraAccessibilityService.instance
                            if (svc == null) {
                                aiAnalysis = "Enable KIARA Accessibility Service first."
                                return@launch
                            }
                            isAnalyzing = true
                            aiAnalysis = "Capturing screen & generating instant reply..."
                            val snap = svc.captureScreenSnapshot()
                            if (snap.isSensitiveBlocked) {
                                aiAnalysis = snap.toPromptSummary()
                                isAnalyzing = false
                                return@launch
                            }
                            val provider = ChatProviderType.fromId(settings.activeChatProviderId)
                            val model = when (provider) {
                                ChatProviderType.GROQ -> settings.groqModel
                                ChatProviderType.OPENROUTER -> settings.openRouterModel
                                ChatProviderType.CUSTOM -> settings.customModel
                            }
                            val baseUrl = if (provider == ChatProviderType.CUSTOM) settings.customBaseUrl else provider.defaultBaseUrl
                            val key = container.secrets.getChatApiKey(provider.id)
                            val screenshot = if (provider.supportsVision) svc.captureScreenshotBase64Jpeg() else null
                            val sys = SystemPromptBuilder.build(settings, emptyList(), emptyList())
                            val prompt = "Analyze this active Android screen and provide a concise summary plus an instant suggested reply or next action:\n\n${snap.toPromptSummary()}"
                            aiAnalysis = ""
                            container.chatClient.streamChat(
                                provider.displayName, baseUrl, key, model,
                                listOf(ChatPayloadMessage("system", sys), ChatPayloadMessage("user", prompt, screenshot))
                            ).collect { ev ->
                                when (ev) {
                                    is ChatStreamEvent.Token -> aiAnalysis += ev.text
                                    is ChatStreamEvent.Completed -> isAnalyzing = false
                                    is ChatStreamEvent.Error -> { aiAnalysis = ev.message; isAnalyzing = false }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isAnalyzing) "Analyzing..." else "Analyze Screen & Generate Instant Reply") }

                if (aiAnalysis.isNotBlank()) {
                    Text(aiAnalysis, style = MaterialTheme.typography.bodyMedium, color = KiaraPalette.Cyan)
                }
                lastSnapshot?.let {
                    Text("Last captured app: ${it.packageName} (${it.nodes.size} elements)", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Precision Touch & Control Panel
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Precision Screen Touch & Control", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = tapTarget, onValueChange = { tapTarget = it }, label = { Text("Button/Text to Tap") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val ok = KiaraAccessibilityService.instance?.clickNodeByText(tapTarget) == true
                        actionFeedback = if (ok) "Tapped '$tapTarget'." else "Could not tap '$tapTarget'."
                    }) { Text("Tap Text") }
                    OutlinedButton(onClick = {
                        val ok = KiaraAccessibilityService.instance?.navigateBack() == true
                        actionFeedback = if (ok) "Navigated Back." else "Service disabled."
                    }) { Text("Back") }
                    OutlinedButton(onClick = {
                        val ok = KiaraAccessibilityService.instance?.navigateHome() == true
                        actionFeedback = if (ok) "Navigated Home." else "Service disabled."
                    }) { Text("Home") }
                }
                OutlinedTextField(value = typeText, onValueChange = { typeText = it }, label = { Text("Text to Enter in Focused Field") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Button(onClick = {
                    val ok = KiaraAccessibilityService.instance?.setTextOnFocusedInput(typeText) == true
                    actionFeedback = if (ok) "Entered text." else "No non-password input focused."
                }) { Text("Enter Text") }
                actionFeedback?.let { Text(it, color = KiaraPalette.Cyan, style = MaterialTheme.typography.bodyMedium) }
            }
        }

        if (logs.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Accessibility Activity Log", style = MaterialTheme.typography.titleMedium)
                    logs.takeLast(8).reversed().forEach { Text("• $it", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }
    }
}
