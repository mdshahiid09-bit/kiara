# Android Permissions & Platform Limitations

| Permission | Purpose | Platform Limitation |
|---|---|---|
| `RECORD_AUDIO` | Live Voice 16 kHz PCM capture | Never activated silently; UI reflects actual `AudioRecord.RECORDSTATE_RECORDING`. |
| `FOREGROUND_SERVICE_MICROPHONE` | Ongoing Live Voice call notification | Android 14+ restricts background mic starts; must start from foreground UI. |
| `POST_NOTIFICATIONS` | Call, trigger, and download notifications | Runtime permission required on Android 13+. |
| `BIND_ACCESSIBILITY_SERVICE` | Screen Analysis, Instant Reply & Touch Control | Must be enabled manually in Android Settings; automatically pauses on password/OTP/banking screens. |
| `SYSTEM_ALERT_WINDOW` | Optional Floating Screen Assistant orb | User must grant "Display over other apps". |
| `WRITE_SETTINGS` | Direct screen brightness & auto-rotate | User must grant "Modify system settings". |
| `REQUEST_INSTALL_PACKAGES` | Official Android Package Installer handoff | Silent APK install is blocked by Android; user approves install. |
| Wi-Fi / Mobile Data / Airplane | Direct toggles restricted on Android 10+ | KIARA opens official Android Settings panels and reports the OS restriction honestly. |
