package com.skytouch.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

enum class Provider { GEMINI, OPENAI_COMPAT }

data class AgentSettings(
    val provider: Provider = Provider.GEMINI,
    val baseUrl: String = "https://generativelanguage.googleapis.com",
    val apiKey: String = "",
    val model: String = "gemini-2.0-flash",
    val language: String = "auto",
    val maxSteps: Int = 12,
    val elevenLabsKey: String = "",
    val elevenLabsVoiceId: String = ""
)

class SettingsStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context, "skytouch_secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
    fun load(): AgentSettings = AgentSettings(
        provider = runCatching { Provider.valueOf(prefs.getString("provider", "GEMINI")!!) }.getOrDefault(Provider.GEMINI),
        baseUrl = prefs.getString("baseUrl", "https://generativelanguage.googleapis.com") ?: "https://generativelanguage.googleapis.com",
        apiKey = prefs.getString("apiKey", "") ?: "",
        model = prefs.getString("model", "gemini-2.0-flash") ?: "gemini-2.0-flash",
        language = prefs.getString("language", "auto") ?: "auto",
        maxSteps = prefs.getInt("maxSteps", 12).coerceIn(1, 12),
        elevenLabsKey = prefs.getString("elevenLabsKey", "") ?: "",
        elevenLabsVoiceId = prefs.getString("elevenLabsVoiceId", "") ?: ""
    )
    fun save(settings: AgentSettings) {
        prefs.edit()
            .putString("provider", settings.provider.name)
            .putString("baseUrl", settings.baseUrl.trim())
            .putString("apiKey", settings.apiKey)
            .putString("model", settings.model.trim())
            .putString("language", settings.language)
            .putInt("maxSteps", settings.maxSteps.coerceIn(1, 12))
            .putString("elevenLabsKey", settings.elevenLabsKey)
            .putString("elevenLabsVoiceId", settings.elevenLabsVoiceId.trim())
            .apply()
    }
}