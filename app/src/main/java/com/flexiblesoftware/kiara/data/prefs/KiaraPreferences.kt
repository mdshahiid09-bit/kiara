package com.flexiblesoftware.kiara.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.flexiblesoftware.kiara.BuildConfig
import com.flexiblesoftware.kiara.ui.theme.KiaraThemeConfig
import com.flexiblesoftware.kiara.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.kiaraDataStore by preferencesDataStore(name = "kiara_preferences")

enum class AttitudeResponseMode(val label: String, val description: String) {
    CALM_BOUNDARY("Calm Boundary", "Firm, composed, and respectful boundary setting when addressed rudely."),
    SASSY_CLAPBACK("Sassy / Bold Clapback", "Sharp, confident, witty Hinglish comeback matching rude energy without backing down."),
    BOLD_CUSTOM("Unfiltered Custom Rule", "Uses your custom attitude instruction verbatim for how KIARA reacts to rude/abusive input.")
}

@Serializable
data class KiaraSettingsState(
    val onboardingCompleted: Boolean = false,
    val assistantName: String = "KIARA",
    val conversationLanguage: String = BuildConfig.DEFAULT_CONVERSATION_LANGUAGE,
    val conversationLangCode: String = BuildConfig.DEFAULT_CONVERSATION_LANG_CODE,
    val activePersonaId: String = "caring_girlfriend_1",
    val communicationStyle: String = "Warm & Caring",
    val responseLength: String = "Balanced",
    val formality: String = "Friendly",
    val humorLevel: Float = 0.65f,
    val emotionIntensity: Float = 0.8f,
    val attitudeResponseMode: String = AttitudeResponseMode.SASSY_CLAPBACK.name,
    val customAttitudeInstruction: String = "Agar koi badtamizi ya gaali se baat kare toh bilkul dabo mat — sharp, bold aur savage Hinglish tone mein turant barabar ka jawab do.",
    val globalCustomInstructions: String = "",

    // Chat AI Providers (Gemini strictly excluded)
    val activeChatProviderId: String = "groq",
    val fallbackChatProviderId: String = "openrouter",
    val groqModel: String = "llama-3.3-70b-versatile",
    val openRouterModel: String = "meta-llama/llama-3.3-70b-instruct:free",
    val customBaseUrl: String = "",
    val customModel: String = "",
    val chatTemperature: Float = 0.7f,
    val chatTimeoutSeconds: Int = 45,

    // Gemini Live Voice (Separate Subsystem)
    val geminiLiveModel: String = BuildConfig.DEFAULT_GEMINI_LIVE_MODEL,
    val geminiLiveVoice: String = "Aoede",
    val liveVoiceSubtitles: Boolean = true,
    val liveVoiceBargeIn: Boolean = true,

    // Privacy, Memory & Security
    val memoryEnabled: Boolean = true,
    val personalizationEnabled: Boolean = true,
    val privateMode: Boolean = false,
    val appLockEnabled: Boolean = false,
    val confirmSensitiveActions: Boolean = true,

    // Event Triggers & Wake Word
    val eventTriggersMasterEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val wakeWordPhrase: String = "Hey KIARA",
    val floatingOrbEnabled: Boolean = false,

    // Customization & 12 Studios
    val themeMode: String = ThemeMode.DARK.name,
    val accentColorHex: Long = 0xFF22D3EE,
    val secondaryColorHex: Long = 0xFF8B5CF6,
    val fontScale: Float = 1.0f,
    val fontFamily: String = "Default",
    val cornerRadiusDp: Int = 18,
    val orbSizeDp: Int = 156,
    val orbGlowIntensity: Float = 0.75f,
    val animationSpeed: Float = 1.0f,
    val hapticsEnabled: Boolean = true,
    val soundEffectsEnabled: Boolean = false,
    val highContrast: Boolean = false,
    val reducedMotion: Boolean = false,
    val lowEffectsMode: Boolean = false,
    val batterySaverMode: Boolean = false,
    val showQuickActionsOnHome: Boolean = true,
    val showRecentChatsOnHome: Boolean = true,
    val showActiveTasksOnHome: Boolean = true,

    // GitHub Updates
    val githubOwner: String = BuildConfig.DEFAULT_GITHUB_OWNER,
    val githubRepo: String = BuildConfig.DEFAULT_GITHUB_REPO,
    val autoCheckUpdates: Boolean = true,
    val developerOptionsEnabled: Boolean = false
) {
    fun toThemeConfig(): KiaraThemeConfig = KiaraThemeConfig(
        mode = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.DARK),
        accentHex = accentColorHex,
        secondaryAccentHex = secondaryColorHex,
        fontScale = fontScale,
        fontFamily = fontFamily,
        cornerRadiusDp = cornerRadiusDp,
        highContrast = highContrast,
        reducedMotion = reducedMotion || batterySaverMode,
        lowEffectsMode = lowEffectsMode || batterySaverMode
    )
}

class KiaraPreferences(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private object Keys {
        val ONBOARDING = booleanPreferencesKey("onboarding_completed")
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val CONV_LANG = stringPreferencesKey("conv_lang")
        val CONV_LANG_CODE = stringPreferencesKey("conv_lang_code")
        val PERSONA_ID = stringPreferencesKey("persona_id")
        val COMM_STYLE = stringPreferencesKey("comm_style")
        val RESP_LEN = stringPreferencesKey("resp_len")
        val FORMALITY = stringPreferencesKey("formality")
        val HUMOR = floatPreferencesKey("humor")
        val EMOTION = floatPreferencesKey("emotion")
        val ATTITUDE_MODE = stringPreferencesKey("attitude_mode")
        val CUSTOM_ATTITUDE = stringPreferencesKey("custom_attitude")
        val CUSTOM_INSTR = stringPreferencesKey("custom_instr")
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val FALLBACK_PROVIDER = stringPreferencesKey("fallback_provider")
        val GROQ_MODEL = stringPreferencesKey("groq_model")
        val OPENROUTER_MODEL = stringPreferencesKey("openrouter_model")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val CUSTOM_MODEL = stringPreferencesKey("custom_model")
        val CHAT_TEMP = floatPreferencesKey("chat_temp")
        val CHAT_TIMEOUT = intPreferencesKey("chat_timeout")
        val GEMINI_LIVE_MODEL = stringPreferencesKey("gemini_live_model")
        val GEMINI_LIVE_VOICE = stringPreferencesKey("gemini_live_voice")
        val LIVE_SUBTITLES = booleanPreferencesKey("live_subtitles")
        val LIVE_BARGE_IN = booleanPreferencesKey("live_barge_in")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val PERSONALIZATION = booleanPreferencesKey("personalization")
        val PRIVATE_MODE = booleanPreferencesKey("private_mode")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val CONFIRM_SENSITIVE = booleanPreferencesKey("confirm_sensitive")
        val TRIGGERS_MASTER = booleanPreferencesKey("triggers_master")
        val WAKE_WORD = booleanPreferencesKey("wake_word")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val FLOATING_ORB = booleanPreferencesKey("floating_orb")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_HEX = longPreferencesKey("accent_hex")
        val SECONDARY_HEX = longPreferencesKey("secondary_hex")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val FONT_FAMILY = stringPreferencesKey("font_family")
        val CORNER_RADIUS = intPreferencesKey("corner_radius")
        val ORB_SIZE = intPreferencesKey("orb_size")
        val ORB_GLOW = floatPreferencesKey("orb_glow")
        val ANIM_SPEED = floatPreferencesKey("anim_speed")
        val HAPTICS = booleanPreferencesKey("haptics")
        val SOUND_FX = booleanPreferencesKey("sound_fx")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val LOW_EFFECTS = booleanPreferencesKey("low_effects")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        val SHOW_QUICK = booleanPreferencesKey("show_quick")
        val SHOW_RECENT = booleanPreferencesKey("show_recent")
        val SHOW_TASKS = booleanPreferencesKey("show_tasks")
        val GH_OWNER = stringPreferencesKey("gh_owner")
        val GH_REPO = stringPreferencesKey("gh_repo")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update")
        val DEV_OPTS = booleanPreferencesKey("dev_opts")
    }

    val settings: Flow<KiaraSettingsState> = context.kiaraDataStore.data.map { p ->
        val d = KiaraSettingsState()
        KiaraSettingsState(
            onboardingCompleted = p[Keys.ONBOARDING] ?: d.onboardingCompleted,
            assistantName = p[Keys.ASSISTANT_NAME] ?: d.assistantName,
            conversationLanguage = p[Keys.CONV_LANG] ?: d.conversationLanguage,
            conversationLangCode = p[Keys.CONV_LANG_CODE] ?: d.conversationLangCode,
            activePersonaId = p[Keys.PERSONA_ID] ?: d.activePersonaId,
            communicationStyle = p[Keys.COMM_STYLE] ?: d.communicationStyle,
            responseLength = p[Keys.RESP_LEN] ?: d.responseLength,
            formality = p[Keys.FORMALITY] ?: d.formality,
            humorLevel = p[Keys.HUMOR] ?: d.humorLevel,
            emotionIntensity = p[Keys.EMOTION] ?: d.emotionIntensity,
            attitudeResponseMode = p[Keys.ATTITUDE_MODE] ?: d.attitudeResponseMode,
            customAttitudeInstruction = p[Keys.CUSTOM_ATTITUDE] ?: d.customAttitudeInstruction,
            globalCustomInstructions = p[Keys.CUSTOM_INSTR] ?: d.globalCustomInstructions,
            activeChatProviderId = p[Keys.ACTIVE_PROVIDER] ?: d.activeChatProviderId,
            fallbackChatProviderId = p[Keys.FALLBACK_PROVIDER] ?: d.fallbackChatProviderId,
            groqModel = p[Keys.GROQ_MODEL] ?: d.groqModel,
            openRouterModel = p[Keys.OPENROUTER_MODEL] ?: d.openRouterModel,
            customBaseUrl = p[Keys.CUSTOM_BASE_URL] ?: d.customBaseUrl,
            customModel = p[Keys.CUSTOM_MODEL] ?: d.customModel,
            chatTemperature = p[Keys.CHAT_TEMP] ?: d.chatTemperature,
            chatTimeoutSeconds = p[Keys.CHAT_TIMEOUT] ?: d.chatTimeoutSeconds,
            geminiLiveModel = p[Keys.GEMINI_LIVE_MODEL] ?: d.geminiLiveModel,
            geminiLiveVoice = p[Keys.GEMINI_LIVE_VOICE] ?: d.geminiLiveVoice,
            liveVoiceSubtitles = p[Keys.LIVE_SUBTITLES] ?: d.liveVoiceSubtitles,
            liveVoiceBargeIn = p[Keys.LIVE_BARGE_IN] ?: d.liveVoiceBargeIn,
            memoryEnabled = p[Keys.MEMORY_ENABLED] ?: d.memoryEnabled,
            personalizationEnabled = p[Keys.PERSONALIZATION] ?: d.personalizationEnabled,
            privateMode = p[Keys.PRIVATE_MODE] ?: d.privateMode,
            appLockEnabled = p[Keys.APP_LOCK] ?: d.appLockEnabled,
            confirmSensitiveActions = p[Keys.CONFIRM_SENSITIVE] ?: d.confirmSensitiveActions,
            eventTriggersMasterEnabled = p[Keys.TRIGGERS_MASTER] ?: d.eventTriggersMasterEnabled,
            wakeWordEnabled = p[Keys.WAKE_WORD] ?: d.wakeWordEnabled,
            wakeWordPhrase = p[Keys.WAKE_PHRASE] ?: d.wakeWordPhrase,
            floatingOrbEnabled = p[Keys.FLOATING_ORB] ?: d.floatingOrbEnabled,
            themeMode = p[Keys.THEME_MODE] ?: d.themeMode,
            accentColorHex = p[Keys.ACCENT_HEX] ?: d.accentColorHex,
            secondaryColorHex = p[Keys.SECONDARY_HEX] ?: d.secondaryColorHex,
            fontScale = p[Keys.FONT_SCALE] ?: d.fontScale,
            fontFamily = p[Keys.FONT_FAMILY] ?: d.fontFamily,
            cornerRadiusDp = p[Keys.CORNER_RADIUS] ?: d.cornerRadiusDp,
            orbSizeDp = p[Keys.ORB_SIZE] ?: d.orbSizeDp,
            orbGlowIntensity = p[Keys.ORB_GLOW] ?: d.orbGlowIntensity,
            animationSpeed = p[Keys.ANIM_SPEED] ?: d.animationSpeed,
            hapticsEnabled = p[Keys.HAPTICS] ?: d.hapticsEnabled,
            soundEffectsEnabled = p[Keys.SOUND_FX] ?: d.soundEffectsEnabled,
            highContrast = p[Keys.HIGH_CONTRAST] ?: d.highContrast,
            reducedMotion = p[Keys.REDUCED_MOTION] ?: d.reducedMotion,
            lowEffectsMode = p[Keys.LOW_EFFECTS] ?: d.lowEffectsMode,
            batterySaverMode = p[Keys.BATTERY_SAVER] ?: d.batterySaverMode,
            showQuickActionsOnHome = p[Keys.SHOW_QUICK] ?: d.showQuickActionsOnHome,
            showRecentChatsOnHome = p[Keys.SHOW_RECENT] ?: d.showRecentChatsOnHome,
            showActiveTasksOnHome = p[Keys.SHOW_TASKS] ?: d.showActiveTasksOnHome,
            githubOwner = p[Keys.GH_OWNER] ?: d.githubOwner,
            githubRepo = p[Keys.GH_REPO] ?: d.githubRepo,
            autoCheckUpdates = p[Keys.AUTO_UPDATE] ?: d.autoCheckUpdates,
            developerOptionsEnabled = p[Keys.DEV_OPTS] ?: d.developerOptionsEnabled
        )
    }

    suspend fun update(transform: (KiaraSettingsState) -> KiaraSettingsState) {
        val next = transform(settings.first())
        saveAll(next)
    }

    suspend fun saveAll(s: KiaraSettingsState) {
        context.kiaraDataStore.edit { p ->
            p[Keys.ONBOARDING] = s.onboardingCompleted
            p[Keys.ASSISTANT_NAME] = s.assistantName.ifBlank { "KIARA" }
            p[Keys.CONV_LANG] = s.conversationLanguage
            p[Keys.CONV_LANG_CODE] = s.conversationLangCode
            p[Keys.PERSONA_ID] = s.activePersonaId
            p[Keys.COMM_STYLE] = s.communicationStyle
            p[Keys.RESP_LEN] = s.responseLength
            p[Keys.FORMALITY] = s.formality
            p[Keys.HUMOR] = s.humorLevel.coerceIn(0f, 1f)
            p[Keys.EMOTION] = s.emotionIntensity.coerceIn(0f, 1f)
            p[Keys.ATTITUDE_MODE] = s.attitudeResponseMode
            p[Keys.CUSTOM_ATTITUDE] = s.customAttitudeInstruction
            p[Keys.CUSTOM_INSTR] = s.globalCustomInstructions
            p[Keys.ACTIVE_PROVIDER] = s.activeChatProviderId
            p[Keys.FALLBACK_PROVIDER] = s.fallbackChatProviderId
            p[Keys.GROQ_MODEL] = s.groqModel
            p[Keys.OPENROUTER_MODEL] = s.openRouterModel
            p[Keys.CUSTOM_BASE_URL] = s.customBaseUrl
            p[Keys.CUSTOM_MODEL] = s.customModel
            p[Keys.CHAT_TEMP] = s.chatTemperature.coerceIn(0f, 2f)
            p[Keys.CHAT_TIMEOUT] = s.chatTimeoutSeconds.coerceIn(10, 120)
            p[Keys.GEMINI_LIVE_MODEL] = s.geminiLiveModel.ifBlank { BuildConfig.DEFAULT_GEMINI_LIVE_MODEL }
            p[Keys.GEMINI_LIVE_VOICE] = s.geminiLiveVoice
            p[Keys.LIVE_SUBTITLES] = s.liveVoiceSubtitles
            p[Keys.LIVE_BARGE_IN] = s.liveVoiceBargeIn
            p[Keys.MEMORY_ENABLED] = s.memoryEnabled
            p[Keys.PERSONALIZATION] = s.personalizationEnabled
            p[Keys.PRIVATE_MODE] = s.privateMode
            p[Keys.APP_LOCK] = s.appLockEnabled
            p[Keys.CONFIRM_SENSITIVE] = s.confirmSensitiveActions
            p[Keys.TRIGGERS_MASTER] = s.eventTriggersMasterEnabled
            p[Keys.WAKE_WORD] = s.wakeWordEnabled
            p[Keys.WAKE_PHRASE] = s.wakeWordPhrase
            p[Keys.FLOATING_ORB] = s.floatingOrbEnabled
            p[Keys.THEME_MODE] = s.themeMode
            p[Keys.ACCENT_HEX] = s.accentColorHex
            p[Keys.SECONDARY_HEX] = s.secondaryColorHex
            p[Keys.FONT_SCALE] = s.fontScale.coerceIn(0.85f, 1.35f)
            p[Keys.FONT_FAMILY] = s.fontFamily
            p[Keys.CORNER_RADIUS] = s.cornerRadiusDp.coerceIn(4, 28)
            p[Keys.ORB_SIZE] = s.orbSizeDp.coerceIn(96, 220)
            p[Keys.ORB_GLOW] = s.orbGlowIntensity.coerceIn(0f, 1f)
            p[Keys.ANIM_SPEED] = s.animationSpeed.coerceIn(0.5f, 2.0f)
            p[Keys.HAPTICS] = s.hapticsEnabled
            p[Keys.SOUND_FX] = s.soundEffectsEnabled
            p[Keys.HIGH_CONTRAST] = s.highContrast
            p[Keys.REDUCED_MOTION] = s.reducedMotion
            p[Keys.LOW_EFFECTS] = s.lowEffectsMode
            p[Keys.BATTERY_SAVER] = s.batterySaverMode
            p[Keys.SHOW_QUICK] = s.showQuickActionsOnHome
            p[Keys.SHOW_RECENT] = s.showRecentChatsOnHome
            p[Keys.SHOW_TASKS] = s.showActiveTasksOnHome
            p[Keys.GH_OWNER] = s.githubOwner.ifBlank { BuildConfig.DEFAULT_GITHUB_OWNER }
            p[Keys.GH_REPO] = s.githubRepo.ifBlank { BuildConfig.DEFAULT_GITHUB_REPO }
            p[Keys.AUTO_UPDATE] = s.autoCheckUpdates
            p[Keys.DEV_OPTS] = s.developerOptionsEnabled
        }
    }

    suspend fun resetToDefaults() {
        saveAll(KiaraSettingsState(onboardingCompleted = true))
    }

    suspend fun exportJson(): String = json.encodeToString(settings.first())

    suspend fun importJson(raw: String): Result<Unit> = runCatching {
        val decoded = json.decodeFromString<KiaraSettingsState>(raw)
        saveAll(decoded)
    }
}
