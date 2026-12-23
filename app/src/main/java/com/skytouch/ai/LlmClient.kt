package com.skytouch.ai

import com.skytouch.data.AgentSettings
import com.skytouch.data.Provider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class LlmClient {
    // Shared client preserves HTTP connection pooling across planner steps.
    private val client = sharedClient

    companion object {
        private val sharedClient = OkHttpClient.Builder()
            .callTimeout(60, TimeUnit.SECONDS)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    private fun geminiRoot(baseUrl: String): String {
        var clean = baseUrl.trim().trimEnd('/')
        while (clean.endsWith("/v1beta", ignoreCase = true)) {
            clean = clean.dropLast(7).trimEnd('/')
        }
        return clean
    }

    private fun errorMessage(code: Int, raw: String): String {
        val parsed = runCatching {
            val root = JSONObject(raw)
            val error = root.optJSONObject("error") ?: root
            val message = error.optString("message").takeIf { it.isNotBlank() }
            val status = error.optString("status").takeIf { it.isNotBlank() }
            val reason = error.optJSONArray("details")?.let { details ->
                (0 until details.length()).mapNotNull { i ->
                    details.optJSONObject(i)?.optString("reason")?.takeIf(String::isNotBlank)
                }.distinct().joinToString()
            }.orEmpty()
            listOfNotNull(message, status?.let { "status=$it" }, reason.takeIf(String::isNotBlank)?.let { "reason=$it" }).joinToString(" | ")
        }.getOrNull()
        return "AI request failed (HTTP $code): " + (parsed?.takeIf { it.isNotBlank() } ?: raw.ifBlank { "The server returned an empty response body." })
    }

    private fun geminiRequest(settings: AgentSettings, method: String, path: String, body: String? = null): Request {
        val url = (geminiRoot(settings.baseUrl) + "/v1beta/" + path.trimStart('/')).toHttpUrl()
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("x-goog-api-key", settings.apiKey)
        if (method == "POST") builder.post((body ?: "{}").toRequestBody("application/json".toMediaType()))
        else builder.get()
        return builder.build()
    }

    suspend fun listGeminiModels(settings: AgentSettings): List<String> = withContext(Dispatchers.IO) {
        require(settings.apiKey.isNotBlank()) { "Add an API key in Settings first." }
        require(settings.provider == Provider.GEMINI) { "Model discovery is available for Gemini provider." }
        val discovered = linkedSetOf<String>()
        var pageToken: String? = null
        do {
            val path = buildString {
                append("models?pageSize=100")
                pageToken?.takeIf { it.isNotBlank() }?.let {
                    append("&pageToken=").append(android.net.Uri.encode(it))
                }
            }
            client.newCall(geminiRequest(settings, "GET", path)).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IllegalStateException(errorMessage(response.code, raw))
                val root = JSONObject(raw)
                val models = root.optJSONArray("models") ?: JSONArray()
                for (index in 0 until models.length()) {
                    val item = models.optJSONObject(index) ?: continue
                    val methods = item.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                    val supports = (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                    if (supports) {
                        item.optString("name").removePrefix("models/")
                            .takeIf { it.isNotBlank() }?.let(discovered::add)
                    }
                }
                pageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
            }
        } while (pageToken != null)
        val flashModels = discovered.filter { name ->
            name.contains("flash", ignoreCase = true) &&
                !name.contains("image", ignoreCase = true) &&
                !name.contains("tts", ignoreCase = true)
        }
        // Prefer stable, generally available Flash models. Preview/experimental
        // variants are kept as last-resort choices when Google's API exposes them.
        val priority = listOf(
            "gemini-3.8-flash",
            "gemini-3.5-flash",
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3.7-flash",
            "gemini-3.6-flash"
        )
        flashModels.sortedWith(
            compareBy<String> { priority.indexOf(it).let { index -> if (index < 0) Int.MAX_VALUE else index } }
                .thenBy { it }
        )
    }

    suspend fun testConfiguration(settings: AgentSettings): String = withContext(Dispatchers.IO) {
        require(settings.apiKey.isNotBlank()) { "Add an API key in Settings first." }
        if (settings.provider == Provider.GEMINI) {
            val payload = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts",
                JSONArray().put(JSONObject().put("text", "Reply with exactly: OK")))))
                .put("generationConfig", JSONObject().put("maxOutputTokens", 8))
            client.newCall(geminiRequest(settings, "POST", "models/${settings.model.removePrefix("models/")}:generateContent", payload.toString())).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IllegalStateException(errorMessage(response.code, raw))
                "Connection successful • ${settings.model}"
            }
        } else {
            val url = (settings.baseUrl.trimEnd('/') + "/v1/chat/completions").toHttpUrl()
            val payload = JSONObject().put("model", settings.model).put("messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", "Reply with exactly: OK")))
                .put("max_tokens", 8)
            val request = Request.Builder().url(url).header("Authorization", "Bearer ${settings.apiKey}")
                .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IllegalStateException(errorMessage(response.code, raw))
                "Connection successful • ${settings.model}"
            }
        }
    }

    suspend fun complete(settings: AgentSettings, prompt: String): String = withContext(Dispatchers.IO) {
        require(settings.apiKey.isNotBlank()) { "Add an API key in Settings first." }
        if (settings.provider != Provider.GEMINI) {
            val payload = JSONObject().put("model", settings.model)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                .put("response_format", JSONObject().put("type", "json_object"))
            val request = Request.Builder().url(settings.baseUrl.trimEnd('/') + "/v1/chat/completions")
                .header("Authorization", "Bearer ${settings.apiKey}")
                .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IllegalStateException(errorMessage(response.code, raw))
                JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            }
        } else {
            val discovered = runCatching { listGeminiModels(settings) }.getOrDefault(emptyList())
            val candidates = (listOf(settings.model.removePrefix("models/")) + discovered)
                .filter { it.contains("flash", ignoreCase = true) }.distinct().take(5)
                .ifEmpty { listOf(settings.model.removePrefix("models/")) }
            var lastFailure: Throwable? = null
            var answer: String? = null
            for (modelId in candidates) {
                val config = JSONObject().put("responseMimeType", "application/json").put("maxOutputTokens", 1024)
                if (modelId in listOf("gemini-3.8-flash", "gemini-3.7-flash", "gemini-3.6-flash")) {
                    config.put("thinkingConfig", JSONObject().put("thinkingLevel", "LOW"))
                }
                val payload = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                    .put("generationConfig", config)
                val request = geminiRequest(settings, "POST", "models/$modelId:generateContent", payload.toString())
                try {
                    answer = client.newCall(request).execute().use { response ->
                        val raw = response.body?.string().orEmpty()
                        if (!response.isSuccessful) throw IllegalStateException(errorMessage(response.code, raw))
                        JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                    }
                    break
                } catch (failure: Throwable) {
                    lastFailure = failure
                    val msg = failure.message.orEmpty()
                    val retryable = listOf("429", "500", "502", "503", "504").any(msg::contains) ||
                        msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
                        msg.contains("quota", ignoreCase = true) ||
                        msg.contains("temporarily unavailable", ignoreCase = true)
                    if (!retryable) throw failure
                }
            }
            answer ?: throw (lastFailure ?: IllegalStateException("No compatible Gemini Flash model is available."))
        }
    }
}
