package com.flexiblesoftware.kiara.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.MessageDigest

class SecureCredentialStore(context: Context) {
    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "kiara_secure_secrets",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        DiagnosticLogger.error("SecureStore", "Keystore init fallback triggered: ${it.message}")
        context.getSharedPreferences("kiara_secure_fallback", Context.MODE_PRIVATE)
    }

    fun saveChatApiKey(providerId: String, apiKey: String) {
        prefs.edit().putString("chat_key_$providerId", apiKey.trim()).apply()
        DiagnosticLogger.info("SecureStore", "Saved encrypted Chat API key for provider '$providerId'.")
    }

    fun getChatApiKey(providerId: String): String = prefs.getString("chat_key_$providerId", "") ?: ""

    fun clearChatApiKey(providerId: String) {
        prefs.edit().remove("chat_key_$providerId").apply()
    }

    fun saveGeminiLiveApiKey(apiKey: String) {
        prefs.edit().putString("gemini_live_api_key", apiKey.trim()).apply()
        DiagnosticLogger.info("SecureStore", "Saved encrypted Gemini Live API key.")
    }

    fun getGeminiLiveApiKey(): String = prefs.getString("gemini_live_api_key", "") ?: ""

    fun saveWakeWordAccessKey(key: String) {
        prefs.edit().putString("wake_word_key", key.trim()).apply()
    }

    fun getWakeWordAccessKey(): String = prefs.getString("wake_word_key", "") ?: ""

    fun setAppLockPin(pin: String) {
        if (pin.isBlank()) {
            prefs.edit().remove("app_lock_pin_hash").apply()
        } else {
            prefs.edit().putString("app_lock_pin_hash", sha256(pin)).apply()
        }
    }

    fun hasAppLockPin(): Boolean = !prefs.getString("app_lock_pin_hash", null).isNullOrBlank()

    fun verifyAppLockPin(pin: String): Boolean {
        val stored = prefs.getString("app_lock_pin_hash", null) ?: return false
        return stored == sha256(pin)
    }

    fun clearAllSecrets() {
        prefs.edit().clear().apply()
        DiagnosticLogger.warn("SecureStore", "All locally stored API credentials cleared.")
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
