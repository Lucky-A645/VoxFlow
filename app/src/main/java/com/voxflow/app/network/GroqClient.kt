package com.voxflow.app.network

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class GroqClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private var preWarmJob: Deferred<Unit>? = null

    companion object {
        private const val BASE_URL = "https://api.groq.com/openai/v1"
    }

    fun preWarm() {
        if (preWarmJob != null && !preWarmJob!!.isCompleted) return
        preWarmJob = CoroutineScope(Dispatchers.IO).async {
            try {
                val request = Request.Builder()
                    .url("$BASE_URL/models")
                    .head()
                    .build()
                client.newCall(request).execute().use { it.close() }
            } catch (e: Exception) {
                // Silently ignore pre-warm failures
            }
        }
    }

    suspend fun validateAndDiscoverModels(apiKey: String): Pair<String, String> {
        return withTimeoutOrNull(10000) {
            val request = Request.Builder()
                .url("$BASE_URL/models")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body?.string() ?: throw IOException("Empty response")
                val json = JSONObject(body)
                val models = JSONArray(json.getString("data"))
                val modelIds = mutableListOf<String>()
                for (i in 0 until models.length()) {
                    modelIds.add(models.getJSONObject(i).getString("id"))
                }
                GroqModels.pickBestWhisperModels(modelIds)
            }
        } ?: GroqModels.DEFAULT_PRIMARY to GroqModels.DEFAULT_FALLBACK
    }

    suspend fun transcribeWithFallback(
        wavFile: java.io.File,
        apiKey: String,
        languageMode: String,
        customVocab: String,
        primaryModel: String,
        fallbackModel: String,
        onFallbackTriggered: () -> Unit
    ): String {
        val result = transcribeInternal(wavFile, apiKey, languageMode, customVocab, primaryModel)
        if (result != null) return result

        // Fallback triggered
        onFallbackTriggered()
        return transcribeInternal(wavFile, apiKey, languageMode, customVocab, fallbackModel)
            ?: throw IOException("Both primary and fallback models failed")
    }

    private suspend fun transcribeInternal(
        wavFile: java.io.File,
        apiKey: String,
        languageMode: String,
        customVocab: String,
        model: String
    ): String? {
        return withTimeoutOrNull(25000) {
            val prompt = buildPrompt(languageMode, customVocab)
            val language = when (languageMode) {
                "ENGLISH" -> "en"
                "HINDI" -> "hi"
                else -> null // Auto-detect for HINGLISH
            }

            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("model", model)
                .addFormDataPart("response_format", "json")
                .addFormDataPart("temperature", "0")
                .apply {
                    if (prompt.isNotBlank()) addFormDataPart("prompt", prompt)
                    if (language != null) addFormDataPart("language", language)
                    addFormDataPart(
                        "file",
                        "audio.wav",
                        wavFile.asRequestBody("audio/wav".toMediaType())
                    )
                }
                .build()

            val request = Request.Builder()
                .url("$BASE_URL/audio/transcriptions")
                .addHeader("Authorization", "Bearer $apiKey")
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body?.string() ?: ""
                    if (response.code == 429 || response.code >= 500 || errorBody.contains("model_not_found", ignoreCase = true)) {
                        throw IOException("Fallback triggered: HTTP ${response.code}")
                    }
                    throw IOException("HTTP ${response.code}: $errorBody")
                }
                val body = response.body?.string() ?: throw IOException("Empty response")
                val json = JSONObject(body)
                val text = json.getString("text").trim()
                if (text.isBlank()) return@withTimeoutOrNull null
                filterGhostHallucination(text, wavFile.length())
            }
        }
    }

    private fun buildPrompt(languageMode: String, customVocab: String): String {
        val parts = mutableListOf<String>()
        if (languageMode == "HINGLISH") {
            parts.add("This is Hinglish: mixed Hindi and English in Roman script. Preserve code-switching naturally.")
        }
        if (customVocab.isNotBlank()) {
            parts.add("Vocabulary: $customVocab")
        }
        return parts.joinToString(" ")
    }

    private fun filterGhostHallucination(text: String, fileSizeBytes: Long): String {
        val lowerText = text.lowercase().trim()
        val durationSec = fileSizeBytes / (16000 * 2).toDouble() // 16kHz 16-bit mono
        if (durationSec < 1.5 && GroqModels.GHOST_HALLUCINATIONS.any { lowerText.contains(it) }) {
            return ""
        }
        return text
    }

    suspend fun cleanupText(
        rawText: String,
        apiKey: String,
        systemPrompt: String,
        cleanupModel: String
    ): String {
        return withTimeoutOrNull(15000) {
            val requestBody = JSONObject().apply {
                put("model", cleanupModel)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", rawText)
                    })
                })
                put("temperature", 0.1)
                put("max_tokens", 512)
            }.toString()

            val request = Request.Builder()
                .url("$BASE_URL/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .post(requestBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body?.string() ?: throw IOException("Empty response")
                val json = JSONObject(body)
                val choices = json.getJSONArray("choices")
                if (choices.length() == 0) throw IOException("No choices")
                val content = choices.getJSONObject(0).getJSONObject("message").getString("content").trim()
                if (content.isBlank()) throw IOException("Blank response")
                content
            }
        } ?: rawText // Fail-safe: return raw text on ANY error
    }

    fun shutdown() {
        preWarmJob?.cancel()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }
}