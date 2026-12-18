package com.voxflow.app.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TextCleanupService(private val groqClient: GroqClient) {

    private val FILLER_WORDS = setOf(
        "umm", "uhh", "ahh", "er", "hmm", "matlab", "like",
        "umm.", "uhh.", "ahh.", "er.", "hmm.", "matlab.", "like."
    )

    suspend fun cleanup(
        rawText: String,
        apiKey: String,
        systemPrompt: String,
        cleanupModel: String,
        cleanupEnabled: Boolean
    ): String = withContext(Dispatchers.IO) {
        if (!cleanupEnabled) return@withContext rawText

        val words = rawText.split("\\s+".toRegex()).filter { it.isNotBlank() }
        val hasFillers = words.any { FILLER_WORDS.contains(it.lowercase()) }
        if (words.size <= 4 && !hasFillers) {
            return@withContext rawText // Smart Instant Bypass
        }

        groqClient.cleanupText(rawText, apiKey, systemPrompt, cleanupModel)
    }
}