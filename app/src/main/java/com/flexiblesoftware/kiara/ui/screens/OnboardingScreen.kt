package com.flexiblesoftware.kiara.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.data.db.ProfileFieldEntity
import com.flexiblesoftware.kiara.ui.theme.KiaraOrb
import com.flexiblesoftware.kiara.ui.theme.OrbState
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(container: KiaraAppContainer, onFinished: () -> Unit) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var userName by remember { mutableStateOf("") }
    var groqKey by remember { mutableStateOf(container.secrets.getChatApiKey("groq")) }
    var geminiKey by remember { mutableStateOf(container.secrets.getGeminiLiveApiKey()) }
    var permissionNote by remember { mutableStateOf("Grant Microphone & Notifications for Live Voice and Reminders.") }

    val perms = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val granted = res.values.count { it }
        permissionNote = "Permissions granted: $granted / ${res.size}. You can adjust anytime in Settings."
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(16.dp))
            KiaraOrb(state = if (step == 0) OrbState.HAPPY else OrbState.IDLE, size = 132.dp)
            Text("Welcome to KIARA", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Step ${step + 1} of 4 • English UI • Default Hinglish Companion",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (step) {
                        0 -> {
                            Text("Meet Your Personal Android AI", style = MaterialTheme.typography.titleMedium)
                            Text("KIARA combines private local storage, Groq/OpenRouter Chat, Gemini 3.8 Live Voice calls, Screen Assistant, and 100% real Android Event Triggers.")
                            OutlinedTextField(
                                value = userName,
                                onValueChange = { userName = it },
                                label = { Text("Your Preferred Name (Optional)") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }
                        1 -> {
                            Text("Core Android Permissions", style = MaterialTheme.typography.titleMedium)
                            Text(permissionNote, style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { permLauncher.launch(perms) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Grant Core Permissions")
                            }
                        }
                        2 -> {
                            Text("Chat AI Setup (Groq / OpenRouter / Custom)", style = MaterialTheme.typography.titleMedium)
                            Text("Chat AI uses Groq, OpenRouter, or custom OpenAI-compatible APIs (Gemini is strictly kept separate for Live Voice). Keys are encrypted via Android Keystore.", style = MaterialTheme.typography.bodyMedium)
                            OutlinedTextField(
                                value = groqKey,
                                onValueChange = { groqKey = it },
                                label = { Text("Groq API Key (Optional now)") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }
                        else -> {
                            Text("Gemini Live Voice Setup (BYOK)", style = MaterialTheme.typography.titleMedium)
                            Text("Enter your free/personal Google AI Studio Gemini API key for real-time BidiGenerateContent voice calls (default model: gemini-3.8-live). Stored locally in Android Keystore.", style = MaterialTheme.typography.bodyMedium)
                            OutlinedTextField(
                                value = geminiKey,
                                onValueChange = { geminiKey = it },
                                label = { Text("Gemini Live API Key (Optional now)") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (step > 0) {
                    OutlinedButton(onClick = { step-- }) { Text("Back") }
                } else {
                    OutlinedButton(onClick = {
                        scope.launch {
                            container.prefs.update { it.copy(onboardingCompleted = true) }
                            onFinished()
                        }
                    }) { Text("Skip Setup") }
                }

                Button(onClick = {
                    if (step < 3) {
                        step++
                    } else {
                        scope.launch {
                            if (userName.isNotBlank()) {
                                container.db.profileMemoryDao().upsertProfileField(
                                    ProfileFieldEntity("preferred_name", "Preferred Name", userName.trim())
                                )
                            }
                            if (groqKey.isNotBlank()) container.secrets.saveChatApiKey("groq", groqKey)
                            if (geminiKey.isNotBlank()) container.secrets.saveGeminiLiveApiKey(geminiKey)
                            container.prefs.update { it.copy(onboardingCompleted = true) }
                            onFinished()
                        }
                    }
                }) {
                    Text(if (step < 3) "Next" else "Launch KIARA")
                }
            }
        }
    }
}
