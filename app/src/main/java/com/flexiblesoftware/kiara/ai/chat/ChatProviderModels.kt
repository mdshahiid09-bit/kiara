package com.flexiblesoftware.kiara.ai.chat

enum class ChatProviderType(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val supportsVision: Boolean
) {
    GROQ(
        id = "groq",
        displayName = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        supportsVision = true
    ),
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "meta-llama/llama-3.3-70b-instruct:free",
        supportsVision = true
    ),
    CUSTOM(
        id = "custom",
        displayName = "Custom OpenAI-Compatible",
        defaultBaseUrl = "",
        defaultModel = "",
        supportsVision = false
    );

    companion object {
        fun fromId(id: String): ChatProviderType = entries.firstOrNull { it.id == id } ?: GROQ
    }
}

data class ChatPayloadMessage(
    val role: String,
    val content: String,
    val base64ImageJpeg: String? = null
)

sealed interface ChatStreamEvent {
    data class Token(val text: String) : ChatStreamEvent
    data class Completed(val fullText: String, val providerLabel: String) : ChatStreamEvent
    data class Error(val message: String) : ChatStreamEvent
}
