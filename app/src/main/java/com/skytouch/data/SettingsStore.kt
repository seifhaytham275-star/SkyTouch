package com.skytouch.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

enum class Provider { GEMINI, OPENAI_COMPAT }

data class AgentSettings(
    val provider: Provider = Provider.GEMINI,
    val baseUrl: String = "https://generativelanguage.googleapis.com",
    val apiKey: String = "",
    val model: String = "gemini-3.8-flash",
    val language: String = "auto",
    val maxSteps: Int = 20,
    val voiceName: String = "",
    val gamingMode: Boolean = false,
    val memoryEnabled: Boolean = true
)

class SettingsStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context, "skytouch_secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    ).also { securePrefs ->
        securePrefs.edit().remove("elevenLabsKey").remove("elevenLabsVoiceId").apply()
    }
    fun load(): AgentSettings {
        val provider = runCatching {
            Provider.valueOf(prefs.getString("provider", "GEMINI")!!)
        }.getOrDefault(Provider.GEMINI)
        return AgentSettings(
            provider = provider,
            baseUrl = prefs.getString("baseUrl", "https://generativelanguage.googleapis.com") ?: "https://generativelanguage.googleapis.com",
            apiKey = prefs.getString("apiKey", "") ?: "",
            model = prefs.getString("model", null)?.takeIf { saved ->
            provider == Provider.OPENAI_COMPAT || saved.contains("flash", ignoreCase = true)
        } ?: "gemini-3.8-flash",
            language = prefs.getString("language", "auto") ?: "auto",
            maxSteps = prefs.getInt("maxSteps", 20).coerceIn(1, 20),
            voiceName = prefs.getString("voiceName", "") ?: "",
            gamingMode = prefs.getBoolean("gamingMode", false),
            memoryEnabled = prefs.getBoolean("memoryEnabled", true)
        )
    }

    fun save(settings: AgentSettings) {
        prefs.edit()
            .putString("provider", settings.provider.name)
            .putString("baseUrl", settings.baseUrl.trim())
            .putString("apiKey", settings.apiKey)
            .putString("model", settings.model.trim())
            .putString("language", settings.language)
            .putInt("maxSteps", settings.maxSteps.coerceIn(1, 20))
            .putString("voiceName", settings.voiceName)
            .putBoolean("gamingMode", settings.gamingMode)
            .putBoolean("memoryEnabled", settings.memoryEnabled)
            .apply()
    }

    fun taskMemory(): String = if (load().memoryEnabled) prefs.getString("taskMemory", "") ?: "" else ""

    fun rememberPreference(note: String) {
        if (!load().memoryEnabled || note.isBlank()) return
        val entries = (prefs.getString("userMemory", "") ?: "").lines()
            .plus(note.trim().take(180)).filter { it.isNotBlank() }.takeLast(20)
        prefs.edit().putString("userMemory", entries.joinToString("\n")).apply()
    }

    fun userMemory(): String = if (load().memoryEnabled) prefs.getString("userMemory", "") ?: "" else ""

    fun clearUserMemory() { prefs.edit().remove("userMemory").remove("taskMemory").apply() }

    fun saveActiveTask(goal: String) {
        if (goal.isNotBlank()) prefs.edit().putString("activeTask", goal.trim().take(500)).apply()
    }

    fun activeTask(): String = prefs.getString("activeTask", "") ?: ""

    fun clearActiveTask() { prefs.edit().remove("activeTask").apply() }

    fun rememberCompletedTask(goal: String) {
        if (!load().memoryEnabled || goal.isBlank()) return
        val entries = (taskMemory().lines() + "- Completed task: " + goal.trim().take(180)).filter { it.isNotBlank() }.takeLast(8)
        prefs.edit().putString("taskMemory", entries.joinToString("\n")).apply()
    }
}