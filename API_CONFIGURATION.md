# API Configuration & Provider Separation (100% Free BYOK)

KIARA keeps **Chat AI** and **Live Voice** completely separate and stores all user-entered API keys locally inside Android Keystore-backed `EncryptedSharedPreferences`.

## 1. Chat AI Providers (Google Gemini Strictly Excluded)
- **Groq:** `https://api.groq.com/openai/v1` (default model: `llama-3.3-70b-versatile`)
- **OpenRouter:** `https://openrouter.ai/api/v1` (default model: `meta-llama/llama-3.3-70b-instruct:free`)
- **Custom OpenAI-Compatible:** Any non-Gemini OpenAI-compatible endpoint + model ID.
- `OpenAiCompatibleChatClient.validateNotGeminiUrl()` actively blocks Gemini endpoints in Chat.

## 2. Live Voice Subsystem (Gemini Live ONLY)
- **Official Protocol:** `BidiGenerateContent` over WebSocket (`wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent`).
- **Verified Default Model:** `gemini-3.8-live` (Generally Available per Google AI Studio documentation: https://aistudio.google.com/docs/models/gemini-3.8-live).
- **Audio Formats:** 16 kHz 16-bit mono little-endian PCM input; 24 kHz 16-bit mono little-endian PCM output.
- **Female Prebuilt Voices:** `Aoede` (default), `Kore`, `Leda`, `Zephyr`, `Despina`, `Callirrhoe`.
- **Provider Content Filter Note:** While KIARA supports customizable Disrespect/Attitude Response Modes in Persona Studio, cloud providers (Groq, Gemini) enforce server-side content safety policies that may soften explicit profanity. OpenRouter / Custom OpenAI-compatible endpoints offer broader model choice.
