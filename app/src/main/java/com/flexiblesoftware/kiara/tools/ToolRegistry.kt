package com.flexiblesoftware.kiara.tools

import com.flexiblesoftware.kiara.automation.KiaraAccessibilityService
import com.flexiblesoftware.kiara.automation.PhoneControlManager
import com.flexiblesoftware.kiara.data.db.AuditLogEntity
import com.flexiblesoftware.kiara.data.db.KiaraDatabase
import com.flexiblesoftware.kiara.data.db.NoteEntity
import com.flexiblesoftware.kiara.data.db.ReminderTaskEntity
import com.flexiblesoftware.kiara.data.prefs.KiaraPreferences
import com.flexiblesoftware.kiara.security.DiagnosticLogger
import kotlinx.coroutines.flow.first

enum class ToolRisk { LOW, MEDIUM, HIGH }

data class ToolDescriptor(
    val name: String,
    val description: String,
    val risk: ToolRisk,
    val requiresConfirmation: Boolean,
    val requiredPermission: String? = null
)

data class ToolExecutionResult(
    val toolName: String,
    val success: Boolean,
    val verifiedOutput: String,
    val requiresUserConfirmation: Boolean = false
)

class CommandExecutionEngine(
    private val prefs: KiaraPreferences,
    private val db: KiaraDatabase,
    private val phoneControl: PhoneControlManager
) {
    val registeredTools: List<ToolDescriptor> = listOf(
        ToolDescriptor("set_language", "Change KIARA conversation language (e.g. Hindi, Hinglish, English)", ToolRisk.LOW, false),
        ToolDescriptor("set_chat_provider", "Switch default Chat AI provider (groq, openrouter, custom)", ToolRisk.MEDIUM, true),
        ToolDescriptor("set_brightness", "Set screen brightness percentage (5-100)", ToolRisk.LOW, false, "WRITE_SETTINGS"),
        ToolDescriptor("set_media_volume", "Set phone media volume percentage (0-100)", ToolRisk.LOW, false),
        ToolDescriptor("toggle_flashlight", "Turn device flashlight ON or OFF", ToolRisk.LOW, false),
        ToolDescriptor("open_settings_panel", "Open Android system settings panel (wifi, mobile_data, bluetooth, airplane, hotspot, vpn, battery_saver)", ToolRisk.LOW, false),
        ToolDescriptor("open_app", "Launch an installed Android app by name", ToolRisk.LOW, false),
        ToolDescriptor("install_app_play_store", "Search and open an app in Google Play Store for user-confirmed installation", ToolRisk.MEDIUM, false),
        ToolDescriptor("set_low_effects", "Enable or disable Low-Effects / Battery-friendly animation mode", ToolRisk.LOW, false),
        ToolDescriptor("create_note", "Create and save a persistent note", ToolRisk.LOW, false),
        ToolDescriptor("create_reminder", "Create a persistent task or reminder", ToolRisk.LOW, false),
        ToolDescriptor("analyze_screen", "Capture and analyze current active screen via Accessibility Service", ToolRisk.MEDIUM, false, "ACCESSIBILITY"),
        ToolDescriptor("screen_tap_text", "Tap a visible button or text control on screen via Accessibility Service", ToolRisk.HIGH, true, "ACCESSIBILITY"),
        ToolDescriptor("screen_back", "Navigate back using Accessibility Service", ToolRisk.LOW, false, "ACCESSIBILITY"),
        ToolDescriptor("device_status", "Read real battery percentage and available internal storage", ToolRisk.LOW, false)
    )

    suspend fun interpretAndExecute(naturalCommand: String, confirmed: Boolean = false): ToolExecutionResult {
        val cmd = naturalCommand.trim()
        val lower = cmd.lowercase()
        val (toolName, params) = classifyNaturalLanguage(cmd, lower)
        return executeTool(toolName, params, source = "COMMAND", confirmed = confirmed)
    }

    private fun classifyNaturalLanguage(raw: String, lower: String): Pair<String, Map<String, String>> {
        val number = Regex("(\\d{1,3})").find(lower)?.groupValues?.get(1)
        return when {
            lower.contains("brightness") -> "set_brightness" to mapOf("percent" to (number ?: "50"))
            lower.contains("volume") -> "set_media_volume" to mapOf("percent" to (number ?: "60"))
            lower.contains("flashlight") || lower.contains("torch") -> "toggle_flashlight" to mapOf("enable" to (!lower.contains("off") && !lower.contains("band")).toString())
            lower.contains("mobile data") -> "open_settings_panel" to mapOf("panel" to "mobile_data")
            lower.contains("wi-fi") || lower.contains("wifi") -> "open_settings_panel" to mapOf("panel" to "wifi")
            lower.contains("bluetooth") -> "open_settings_panel" to mapOf("panel" to "bluetooth")
            lower.contains("airplane") -> "open_settings_panel" to mapOf("panel" to "airplane")
            lower.contains("hotspot") -> "open_settings_panel" to mapOf("panel" to "hotspot")
            lower.contains("vpn") -> "open_settings_panel" to mapOf("panel" to "vpn")
            lower.contains("language") && lower.contains("hindi") -> "set_language" to mapOf("language" to "Hindi", "code" to "hi-IN")
            lower.contains("language") && lower.contains("english") -> "set_language" to mapOf("language" to "English", "code" to "en-US")
            lower.contains("language") && lower.contains("hinglish") -> "set_language" to mapOf("language" to "Hinglish", "code" to "hi-en")
            lower.contains("groq") && (lower.contains("default") || lower.contains("provider")) -> "set_chat_provider" to mapOf("provider" to "groq")
            lower.contains("openrouter") && (lower.contains("default") || lower.contains("provider")) -> "set_chat_provider" to mapOf("provider" to "openrouter")
            lower.contains("animation") && (lower.contains("low") || lower.contains("kam")) -> "set_low_effects" to mapOf("enable" to "true")
            lower.contains("play store") || lower.contains("install") -> {
                val target = raw.replace(Regex("(?i)(play store|se|install|karke|open|karo|app)"), "").trim().ifBlank { "WhatsApp" }
                "install_app_play_store" to mapOf("app" to target)
            }
            lower.contains("screen") && (lower.contains("analyze") || lower.contains("padho") || lower.contains("dekho")) -> "analyze_screen" to emptyMap()
            lower.startsWith("tap ") || lower.startsWith("click ") -> "screen_tap_text" to mapOf("text" to raw.substringAfter(" ").trim())
            lower.contains("note") && (lower.contains("save") || lower.contains("add") || lower.contains("likho")) -> "create_note" to mapOf("title" to "Voice Note", "body" to raw)
            lower.contains("remind") || lower.contains("task") -> "create_reminder" to mapOf("title" to raw)
            lower.contains("battery") || lower.contains("storage") -> "device_status" to emptyMap()
            lower.startsWith("open ") || lower.contains("kholo") -> {
                val app = raw.replace(Regex("(?i)(open|kholo|app|karo)"), "").trim()
                "open_app" to mapOf("app" to app)
            }
            else -> "device_status" to emptyMap()
        }
    }

    suspend fun executeTool(
        toolName: String,
        params: Map<String, String>,
        source: String = "COMMAND",
        confirmed: Boolean = false
    ): ToolExecutionResult {
        val desc = registeredTools.firstOrNull { it.name == toolName }
            ?: return ToolExecutionResult(toolName, false, "Unknown tool '$toolName'.")

        val requireConfirm = prefs.settings.first().confirmSensitiveActions && desc.requiresConfirmation
        if (requireConfirm && !confirmed) {
            db.automationDao().insertAuditLog(AuditLogEntity(source = source, action = toolName, status = "BLOCKED", details = "Awaiting user confirmation."))
            return ToolExecutionResult(toolName, false, "Confirmation required before running '${desc.name}'.", requiresUserConfirmation = true)
        }

        val outcome = when (toolName) {
            "set_language" -> {
                val lang = params["language"] ?: "Hinglish"
                val code = params["code"] ?: "hi-en"
                prefs.update { it.copy(conversationLanguage = lang, conversationLangCode = code) }
                ToolExecutionResult(toolName, true, "Verified: Conversation language updated to $lang ($code). UI remains English.")
            }
            "set_chat_provider" -> {
                val provider = params["provider"] ?: "groq"
                prefs.update { it.copy(activeChatProviderId = provider) }
                ToolExecutionResult(toolName, true, "Verified: Active Chat provider switched to $provider.")
            }
            "set_brightness" -> {
                val res = phoneControl.setBrightnessPercent(params["percent"]?.toIntOrNull() ?: 50)
                ToolExecutionResult(toolName, res.success, res.message)
            }
            "set_media_volume" -> {
                val res = phoneControl.setMediaVolumePercent(params["percent"]?.toIntOrNull() ?: 60)
                ToolExecutionResult(toolName, res.success, res.message)
            }
            "toggle_flashlight" -> {
                val res = phoneControl.toggleFlashlight(params["enable"]?.toBooleanStrictOrNull() ?: true)
                ToolExecutionResult(toolName, res.success, res.message)
            }
            "open_settings_panel" -> {
                val res = phoneControl.openSystemPanel(params["panel"] ?: "settings")
                ToolExecutionResult(toolName, res.success, res.message)
            }
            "open_app" -> {
                val res = phoneControl.openAppByName(params["app"] ?: "")
                ToolExecutionResult(toolName, res.success, res.message)
            }
            "install_app_play_store" -> {
                val res = phoneControl.openPlayStoreSearch(params["app"] ?: "")
                ToolExecutionResult(toolName, res.success, res.message)
            }
            "set_low_effects" -> {
                val en = params["enable"]?.toBooleanStrictOrNull() ?: true
                prefs.update { it.copy(lowEffectsMode = en) }
                ToolExecutionResult(toolName, true, "Verified: Low-Effects animation mode set to ${if (en) "ON" else "OFF"}.")
            }
            "create_note" -> {
                db.productivityDao().upsertNote(NoteEntity(title = params["title"] ?: "KIARA Note", body = params["body"] ?: ""))
                ToolExecutionResult(toolName, true, "Saved note to local storage.")
            }
            "create_reminder" -> {
                db.productivityDao().upsertTask(ReminderTaskEntity(title = params["title"] ?: "KIARA Task"))
                ToolExecutionResult(toolName, true, "Saved task/reminder to Task Manager.")
            }
            "analyze_screen" -> {
                val svc = KiaraAccessibilityService.instance
                if (svc == null) ToolExecutionResult(toolName, false, "Enable KIARA Accessibility Service in Android Settings first.")
                else ToolExecutionResult(toolName, true, svc.captureScreenSnapshot().toPromptSummary())
            }
            "screen_tap_text" -> {
                val svc = KiaraAccessibilityService.instance
                if (svc == null) ToolExecutionResult(toolName, false, "KIARA Accessibility Service is not enabled.")
                else {
                    val ok = svc.clickNodeByText(params["text"] ?: "")
                    ToolExecutionResult(toolName, ok, if (ok) "Tapped '${params["text"]}'." else "Could not find or tap '${params["text"]}'.")
                }
            }
            "screen_back" -> {
                val ok = KiaraAccessibilityService.instance?.navigateBack() == true
                ToolExecutionResult(toolName, ok, if (ok) "Navigated back." else "Accessibility Service not enabled.")
            }
            "device_status" -> ToolExecutionResult(toolName, true, phoneControl.getBatteryAndStorageSummary())
            else -> ToolExecutionResult(toolName, false, "Tool '$toolName' not implemented.")
        }

        db.automationDao().insertAuditLog(
            AuditLogEntity(
                source = source,
                action = toolName,
                status = if (outcome.success) "SUCCESS" else "FAILED",
                details = outcome.verifiedOutput.take(300)
            )
        )
        DiagnosticLogger.info("ToolEngine", "[$source] $toolName -> ${outcome.success}: ${outcome.verifiedOutput.take(120)}")
        return outcome
    }
}
