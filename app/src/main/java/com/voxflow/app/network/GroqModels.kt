package com.voxflow.app.network

object GroqModels {

    const val DEFAULT_PRIMARY = "whisper-large-v3-turbo"
    const val DEFAULT_FALLBACK = "whisper-large-v3"
    const val DEFAULT_CLEANUP = "llama-3.1-8b-instant"

    // Strict blocklist - NEVER select English-only distil models
    val BLOCKLIST = setOf("distil-whisper-large-v3-en")

    // Whisper ghost hallucinations to filter for short audio
    val GHOST_HALLUCINATIONS = setOf(
        "thank you.", "thank you", "thanks for watching", "thanks for watching.",
        "subtitles by", "subtitle by", "caption by", "captions by",
        "transcribed by", "transcription by", "translation by",
        "follow for more", "like and subscribe", "subscribe to",
        "thanks.", "thx", "ty", "thank you for watching"
    )

    fun isValidWhisperModel(model: String): Boolean {
        return !BLOCKLIST.contains(model) && model.contains("whisper", ignoreCase = true)
    }

    fun pickBestWhisperModels(availableModels: List<String>): Pair<String, String> {
        val whisperModels = availableModels
            .filter { isValidWhisperModel(it) }
            .sortedByDescending { it } // Newest first

        val primary = whisperModels.firstOrNull { it.contains("turbo", ignoreCase = true) }
            ?: whisperModels.firstOrNull()
            ?: DEFAULT_PRIMARY

        val fallback = whisperModels.firstOrNull { it != primary }
            ?: DEFAULT_FALLBACK

        return primary to fallback
    }
}