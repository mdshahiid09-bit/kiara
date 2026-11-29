# KIARA — Native Android AI Assistant (`v1.0.0`)

**Package ID:** `com.flexiblesoftware.kiara`  
**Platform:** Native Kotlin + Jetpack Compose + Material 3 (`minSdk 26`, `targetSdk/compileSdk 35`)  
**Repository:** `https://github.com/mdshahiid09-bit/kiara`

## Key Capabilities
- **English UI + Default Hinglish (`hi-en`) Companion:** Feminine conversational tone with searchable language switcher.
- **Strict AI Subsystem Separation:**
  - **Chat AI:** Groq, OpenRouter, and Custom OpenAI-compatible APIs (Google Gemini is strictly excluded from Chat).
  - **Live Voice:** Gemini Live ONLY via official `BidiGenerateContent` WebSocket (`gemini-3.8-live` default, 16 kHz PCM in / 24 kHz PCM out, female prebuilt voices `Aoede`, `Kore`, `Leda`, `Zephyr`, `Despina`, `Callirrhoe`).
- **Full-Screen AI Voice Call & Native Ongoing Notification:** Single-owner thread-safe `AudioRecord` engine with real amplitude waveform and `foregroundServiceType="microphone"` notification controls.
- **100 Female Personas + Disrespect/Attitude Response Mode:** Includes 10 dedicated **Caring Girlfriend** presets and configurable rude-input reaction modes (*Calm Boundary*, *Sassy / Bold Clapback*, *Unfiltered Custom Rule*).
- **Screen Analysis, Instant Reply & Touch Control:** User-enabled `KiaraAccessibilityService` + optional floating mini-orb overlay with automatic banking/OTP/password safety guardrails.
- **100% Real Android Event Triggers:** Dedicated Event Triggers screen with master & per-trigger toggles for Charger, Battery %, Wi-Fi, Bluetooth, Screen Unlock, Daily Time Schedules, and App Launch.
- **12 Customization Studios & 4 GB RAM Optimization:** Orb, Theme (Dark/AMOLED/Light), UI/UX, Animation, Typography, Component, Icon, Voice FX, Notification, Interaction, Accessibility, and Performance Studio.
- **GitHub Releases Forced-Update System:** Animated full-screen update gate, in-app APK downloader, SHA-256 + package ID + signing certificate + anti-downgrade verification, and official Android Package Installer handoff.

## Documentation Index
- [TERMUX_GITHUB_GUIDE.md](TERMUX_GITHUB_GUIDE.md) — Exact Termux-to-GitHub workflow for `mdshahiid09-bit/kiara`
- [KEYSTORE_AND_SIGNING.md](KEYSTORE_AND_SIGNING.md) — Permanent release keystore generation & GitHub Secrets
- [GITHUB_ACTIONS.md](GITHUB_ACTIONS.md) — CI Debug APK & Signed Release workflows
- [GITHUB_RELEASE_UPDATES.md](GITHUB_RELEASE_UPDATES.md) — Forced-update policy & `release-metadata.json` schema
- [API_CONFIGURATION.md](API_CONFIGURATION.md) — BYOK Chat & Gemini Live setup
- [ANDROID_PERMISSIONS.md](ANDROID_PERMISSIONS.md) — Permissions & Android 14/15 platform limits
- [ARCHITECTURE.md](ARCHITECTURE.md) — Clean modular architecture & tool registry
- [TESTING.md](TESTING.md) — Unit tests & manual QA checklist
