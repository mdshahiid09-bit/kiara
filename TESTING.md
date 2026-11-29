# Testing & Quality Assurance Report

## Automated Unit Tests Included (`app/src/test/java/com/flexiblesoftware/kiara/`)
1. `ApkSecurityVerifierTest.kt` — Validates legitimate signed upgrade pass, SHA-256 mismatch rejection, package ID mismatch rejection, downgrade rejection, and signing certificate mismatch rejection.
2. `PersonaAndPromptTest.kt` — Verifies all 100 female personas, Caring Girlfriend category presence, Hinglish `hi-en` feminine default, and Disrespect/Attitude Response Mode prompt injection.
3. `ChatProviderSeparationTest.kt` — Verifies Gemini URLs are blocked from Chat AI, Groq/OpenRouter allowed, and `DiagnosticLogger` redacts API keys (`AIza...`, `gsk_...`, `sk-...`).
4. `MicStateMachineReliabilityTest.kt` — Verifies 100-cycle capture/mute/stop state machine transitions leave zero stale capture state.

## Build & Execution Status
- **Static Verification Performed in Sandbox:** All Kotlin, XML, Gradle, and GitHub Actions files were programmatically audited for valid XML parsing, balanced delimiters, exact package ID (`com.flexiblesoftware.kiara`), zero forbidden branding/placeholders, and complete documentation.
- **Gradle Execution Note:** The generation sandbox has no outbound internet access to download Maven/Android SDK artifacts. Run `android-ci.yml` on GitHub Actions (see `TERMUX_GITHUB_GUIDE.md`) to execute `gradle testDebugUnitTest assembleDebug` against live Android SDK 35.

## Recommended On-Device Manual QA (Android 14/15, 4 GB RAM)
- Complete Onboarding → enter Groq & Gemini keys → verify persistence after force-stop.
- Start Gemini Live call → verify live waveform, Mute/Unmute, Speaker/Bluetooth, Minimize, Ongoing Notification actions, and End Call cleanup.
- Enable Accessibility Service → test Screen Analysis & Instant Reply + verify automatic block on a password/UPI screen.
- Toggle Event Triggers (Charger Connected, Battery Low, Test Fire) → verify notifications and audit log entries.
