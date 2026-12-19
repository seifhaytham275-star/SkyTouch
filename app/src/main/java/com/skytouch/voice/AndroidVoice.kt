package com.skytouch.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

class AndroidVoice(
    context: Context,
    language: String,
    preferredVoiceName: String = ""
) : TextToSpeech.OnInitListener {
    private var engine: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    @Volatile private var ready = false
    @Volatile private var preferredName = preferredVoiceName
    private val locale = when (language) {
        "ar-EG" -> Locale("ar", "EG")
        "en-US" -> Locale.US
        else -> Locale.getDefault()
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            engine?.setSpeechRate(0.94f)
            engine?.setPitch(1.02f)
            chooseBestVoice()
        }
    }

    @Synchronized
    private fun chooseBestVoice() {
        val tts = engine ?: return
        val voices = tts.voices.orEmpty()
        val preferred = voices.firstOrNull { it.name == preferredName }
        val matching = voices.filter { it.locale.language == locale.language }
        val selected = preferred ?: matching.sortedWith(
            compareByDescending<Voice> { it.isNetworkConnectionRequired }
                .thenByDescending { it.quality }
                .thenBy { it.latency }
        ).firstOrNull()
        if (selected != null) {
            tts.voice = selected
            tts.setLanguage(selected.locale)
        } else {
            tts.setLanguage(locale)
        }
    }

    fun availableVoiceNames(): List<String> =
        engine?.voices.orEmpty()
            .filter { it.locale.language == locale.language }
            .sortedWith(compareByDescending<Voice> { it.isNetworkConnectionRequired }.thenByDescending { it.quality })
            .map { it.name }

    fun selectVoice(name: String) {
        preferredName = name.trim()
        if (ready) chooseBestVoice()
    }

    fun speak(text: String) {
        if (ready && text.isNotBlank()) {
            engine?.speak(text.take(1200), TextToSpeech.QUEUE_FLUSH, null, "skytouch-status")
        }
    }

    fun stopSpeaking() {
        engine?.stop()
    }

    fun shutdown() {
        ready = false
        engine?.stop()
        engine?.shutdown()
        engine = null
    }
}
