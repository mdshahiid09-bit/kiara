package com.flexiblesoftware.kiara.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.flexiblesoftware.kiara.KiaraAppContainer
import com.flexiblesoftware.kiara.ai.chat.ChatPayloadMessage
import com.flexiblesoftware.kiara.ai.chat.ChatProviderType
import com.flexiblesoftware.kiara.ai.chat.ChatStreamEvent
import com.flexiblesoftware.kiara.data.db.ConversationEntity
import com.flexiblesoftware.kiara.data.db.MessageEntity
import com.flexiblesoftware.kiara.data.prefs.KiaraSettingsState
import com.flexiblesoftware.kiara.domain.persona.SystemPromptBuilder
import com.flexiblesoftware.kiara.ui.theme.KiaraPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(container: KiaraAppContainer, settings: KiaraSettingsState) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val conversations by container.db.chatDao().observeConversations().collectAsState(initial = emptyList())
    var activeConversationId by remember { mutableLongStateOf(-1L) }

    LaunchedEffect(conversations) {
        if (activeConversationId <= 0L && conversations.isNotEmpty()) {
            activeConversationId = conversations.first().id
        }
    }

    val messages by if (activeConversationId > 0L) {
        container.db.chatDao().observeMessages(activeConversationId).collectAsState(initial = emptyList())
    } else {
        remember { mutableStateOf(emptyList()) }
    }

    var input by remember { mutableStateOf("") }
    var streamingReply by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val provider = ChatProviderType.fromId(settings.activeChatProviderId)
    val activeModel = when (provider) {
        ChatProviderType.GROQ -> settings.groqModel
        ChatProviderType.OPENROUTER -> settings.openRouterModel
        ChatProviderType.CUSTOM -> settings.customModel
    }
    val baseUrl = when (provider) {
        ChatProviderType.CUSTOM -> settings.customBaseUrl
        else -> provider.defaultBaseUrl
    }

    fun sendUserMessage(text: String) {
        if (text.isBlank() || isGenerating) return
        errorBanner = null
        activeJob = scope.launch {
            isGenerating = true
            streamingReply = ""
            val cid = if (activeConversationId > 0L) {
                activeConversationId
            } else {
                val created = container.db.chatDao().insertConversation(
                    ConversationEntity(title = text.take(40), providerId = provider.id, modelName = activeModel)
                )
                activeConversationId = created
                created
            }
            container.db.chatDao().insertMessage(MessageEntity(conversationId = cid, role = "user", content = text))
            val history = container.db.chatDao().getMessagesOnce(cid).takeLast(14)
            val profile = container.db.profileMemoryDao().getProfileOnce()
            val memories = container.db.profileMemoryDao().getMemoriesOnce()
            val sysPrompt = SystemPromptBuilder.build(settings, profile, memories)

            val payload = buildList {
                add(ChatPayloadMessage("system", sysPrompt))
                history.forEach { add(ChatPayloadMessage(it.role, it.content)) }
            }
            val apiKey = container.secrets.getChatApiKey(provider.id)
            container.chatClient.streamChat(
                providerLabel = provider.displayName,
                baseUrl = baseUrl,
                apiKey = apiKey,
                model = activeModel,
                messages = payload,
                temperature = settings.chatTemperature,
                timeoutSec = settings.chatTimeoutSeconds
            ).collect { ev ->
                when (ev) {
                    is ChatStreamEvent.Token -> streamingReply += ev.text
                    is ChatStreamEvent.Completed -> {
                        if (ev.fullText.isNotBlank()) {
                            container.db.chatDao().insertMessage(
                                MessageEntity(conversationId = cid, role = "assistant", content = ev.fullText, providerTag = ev.providerLabel)
                            )
                        }
                        streamingReply = ""
                        isGenerating = false
                    }
                    is ChatStreamEvent.Error -> {
                        errorBanner = ev.message
                        streamingReply = ""
                        isGenerating = false
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("${settings.assistantName} Chat", style = MaterialTheme.typography.titleMedium)
                Text("${provider.displayName} • $activeModel", style = MaterialTheme.typography.labelSmall, color = KiaraPalette.Cyan)
            }
            Row {
                IconButton(onClick = {
                    scope.launch {
                        val id = container.db.chatDao().insertConversation(
                            ConversationEntity(title = "New Conversation", providerId = provider.id, modelName = activeModel)
                        )
                        activeConversationId = id
                    }
                }) { Icon(Icons.Default.Add, contentDescription = "New Conversation") }
                if (activeConversationId > 0L) {
                    IconButton(onClick = {
                        val current = conversations.firstOrNull { it.id == activeConversationId }
                        if (current != null) {
                            scope.launch {
                                container.db.chatDao().deleteConversation(current)
                                activeConversationId = -1L
                            }
                        }
                    }) { Icon(Icons.Default.Delete, contentDescription = "Delete Conversation") }
                }
            }
        }

        errorBanner?.let {
            Card(colors = CardDefaults.cardColors(containerColor = KiaraPalette.Error.copy(alpha = 0.18f))) {
                Text(it, modifier = Modifier.padding(10.dp), color = KiaraPalette.Error, style = MaterialTheme.typography.bodyMedium)
            }
        }

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (messages.isEmpty() && streamingReply.isBlank()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Text(
                            "Start chatting with ${settings.assistantName} in ${settings.conversationLanguage}. Chat AI uses Groq, OpenRouter, or custom OpenAI-compatible providers (Gemini is reserved for Live Voice).",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isUser) KiaraPalette.SurfaceElevated else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (isUser) "You" else settings.assistantName,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isUser) KiaraPalette.Cyan else KiaraPalette.Violet
                            )
                            IconButton(onClick = { clipboard.setText(AnnotatedString(msg.content)) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy message")
                            }
                        }
                        Text(msg.content, style = MaterialTheme.typography.bodyLarge)
                        if (msg.providerTag.isNotBlank()) {
                            Text(msg.providerTag, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (streamingReply.isNotBlank()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${settings.assistantName} (streaming...)", style = MaterialTheme.typography.labelLarge, color = KiaraPalette.Violet)
                            Text(streamingReply, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Message ${settings.assistantName}...") },
                modifier = Modifier.weight(1f),
                maxLines = 4
            )
            if (isGenerating) {
                IconButton(onClick = { activeJob?.cancel(); isGenerating = false }) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop Generation", tint = KiaraPalette.Error)
                }
            } else {
                IconButton(onClick = {
                    val toSend = input.trim()
                    input = ""
                    sendUserMessage(toSend)
                }) {
                    Icon(Icons.Default.Send, contentDescription = "Send", tint = KiaraPalette.Cyan)
                }
            }
        }
    }
}
