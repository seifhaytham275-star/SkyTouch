package com.skytouch.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class AndroidVoice(context: Context, language: String) : TextToSpeech.OnInitListener {
    private var engine: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    @Volatile private var ready = false
    private val locale = when (language) {
        "ar-EG" -> Locale("ar", "EG")
        "en-US" -> Locale.US
        else -> Locale.getDefault()
    }
    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) engine?.language = locale
    }
    fun speak(text: String) {
        if (ready && text.isNotBlank()) engine?.speak(text.take(1200), TextToSpeech.QUEUE_FLUSH, null, "skytouch-status")
    }
    fun stopSpeaking() { engine?.stop() }
    fun shutdown() { ready = false; engine?.stop(); engine?.shutdown(); engine = null }
}
