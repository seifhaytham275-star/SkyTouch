package com.skytouch.ai

import com.skytouch.data.AgentSettings
import com.skytouch.data.Provider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class LlmClient {
    private val client = OkHttpClient.Builder()
        .callTimeout(35, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun complete(settings: AgentSettings, prompt: String): String = withContext(Dispatchers.IO) {
        require(settings.apiKey.isNotBlank()) { "Add an API key in Settings first." }
        val (url, body) = if (settings.provider == Provider.GEMINI) {
            val payload = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
            "${settings.baseUrl.trimEnd('/')}/v1beta/models/${settings.model}:generateContent?key=${settings.apiKey}" to payload.toString()
        } else {
            val payload = JSONObject()
                .put("model", settings.model)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                .put("response_format", JSONObject().put("type", "json_object"))
            "${settings.baseUrl.trimEnd('/')}/v1/chat/completions" to payload.toString()
        }
        val request = Request.Builder()
            .url(url)
            .post(body.toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json")
            .apply {
                if (settings.provider == Provider.OPENAI_COMPAT) header("Authorization", "Bearer ${settings.apiKey}")
            }
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("AI request failed (HTTP ${response.code}): ${raw.take(300)}")
            val json = JSONObject(raw)
            if (settings.provider == Provider.GEMINI) {
                json.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            } else {
                json.getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content")
            }
        }
    }
}
