package com.flexiblesoftware.kiara

import com.flexiblesoftware.kiara.ai.chat.OpenAiCompatibleChatClient
import com.flexiblesoftware.kiara.security.DiagnosticLogger
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatProviderSeparationTest {
    private val client = OpenAiCompatibleChatClient()

    @Test
    fun blocksGeminiUrlsFromChatSubsystem() {
        assertFalse(client.validateNotGeminiUrl("https://generativelanguage.googleapis.com/v1beta"))
        assertFalse(client.validateNotGeminiUrl("https://us-central1-aiplatform.googleapis.com"))
    }

    @Test
    fun allowsGroqAndOpenRouterUrls() {
        assertTrue(client.validateNotGeminiUrl("https://api.groq.com/openai/v1"))
        assertTrue(client.validateNotGeminiUrl("https://openrouter.ai/api/v1"))
    }

    @Test
    fun diagnosticLoggerRedactsApiKeys() {
        val redacted = DiagnosticLogger.redact("Failed with key=AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz and gsk_1234567890abcdef1234")
        assertFalse(redacted.contains("AIzaSy"))
        assertFalse(redacted.contains("gsk_"))
        assertTrue(redacted.contains("[REDACTED]"))
    }
}
