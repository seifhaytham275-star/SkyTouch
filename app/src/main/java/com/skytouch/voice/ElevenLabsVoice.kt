package com.skytouch.voice

import android.content.Context
import android.media.MediaPlayer
import com.skytouch.data.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class ElevenLabsVoice(context: Context) {
    private val app = context.applicationContext
    private val store = SettingsStore(app)
    private val client = OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build()
    @Volatile private var player: MediaPlayer? = null

    suspend fun speak(text: String): Boolean = withContext(Dispatchers.IO) {
        val settings = store.load()
        if (settings.elevenLabsKey.isBlank() || settings.elevenLabsVoiceId.isBlank() || text.isBlank()) return@withContext false
        val payload = JSONObject()
            .put("text", text.take(1800))
            .put("model_id", "eleven_multilingual_v2")
            .put("voice_settings", JSONObject().put("stability", 0.48).put("similarity_boost", 0.78))
        val request = Request.Builder()
            .url("https://api.elevenlabs.io/v1/text-to-speech/${settings.elevenLabsVoiceId}")
            .header("xi-api-key", settings.elevenLabsKey)
            .header("Accept", "audio/mpeg")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext false
            val bytes = response.body?.bytes() ?: return@withContext false
            if (bytes.isEmpty() || bytes.size > 8_000_000) return@withContext false
            val audio = File(app.cacheDir, "skytouch_voice.mp3")
            audio.writeBytes(bytes)
            withContext(Dispatchers.Main) {
                runCatching {
                    player?.release()
                    player = MediaPlayer().apply {
                        setDataSource(audio.absolutePath)
                        setOnCompletionListener { it.release(); if (player === it) player = null }
                        setOnErrorListener { mp, _, _ -> mp.release(); if (player === mp) player = null; true }
                        prepare()
                        start()
                    }
                }.isSuccess
            }
        }
    }

    fun stop() { player?.let { current -> runCatching { current.stop(); current.release() } }; player = null }
}