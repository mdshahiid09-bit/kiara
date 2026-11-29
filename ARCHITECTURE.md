# KIARA Clean Modular Architecture

- **`com.flexiblesoftware.kiara.ui.*`**: Jetpack Compose Material 3 screens, adaptive `KiaraOrb`, 12 Customization Studios, Forced-Update Gate.
- **`com.flexiblesoftware.kiara.data.*`**: Room local database (`11` entities + full-text search DAOs) and DataStore preferences (`KiaraPreferences`).
- **`com.flexiblesoftware.kiara.security.*`**: Android Keystore `EncryptedSharedPreferences`, automatic secret-redacting `DiagnosticLogger`, evidence-based `SafetyAuditEngine`.
- **`com.flexiblesoftware.kiara.ai.chat.*`**: OpenAI-compatible SSE streaming client (Groq, OpenRouter, Custom — Gemini blocked).
- **`com.flexiblesoftware.kiara.voice.*`**: `GeminiLiveClient` (`BidiGenerateContent`), single-owner `AudioSessionManager`, `LiveVoiceController`, `LiveVoiceForegroundService`.
- **`com.flexiblesoftware.kiara.tools.*`**: Universal Natural-Language `CommandExecutionEngine` and registered permission-checked tools.
- **`com.flexiblesoftware.kiara.automation.*`**: `PhoneControlManager`, `KiaraAccessibilityService` (screen analysis + gesture control + banking/OTP guardrails), `FloatingAssistantService`.
- **`com.flexiblesoftware.kiara.triggers.*`**: `EventTriggerEngine` + `EventTriggerReceiver` (real BroadcastReceivers, `ConnectivityManager.NetworkCallback`, `AlarmManager`, and Accessibility app-launch hooks).
- **`com.flexiblesoftware.kiara.update.*`**: `GitHubUpdateManager` + `ApkSecurityVerifier`.
