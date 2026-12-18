package com.voxflow.app.core

class AppToneRouter(private val prefsStore: PrefsStore) {

    enum class AppCategory {
        MESSAGING,
        FORMAL_WORK,
        NOTES_CODE,
        DEFAULT
    }

    data class TonePrompt(
        val systemPrompt: String,
        val category: AppCategory
    )

    fun getTonePrompt(packageName: String): TonePrompt {
        val languageMode = prefsStore.languageMode
        val customTones = prefsStore.customAppTones
        val appToneEnabled = prefsStore.appToneEnabled

        if (!appToneEnabled) {
            return TonePrompt(buildDefaultPrompt(languageMode, ""), AppCategory.DEFAULT)
        }

        // Check custom tones first
        if (customTones.containsKey(packageName)) {
            return TonePrompt(customTones[packageName]!!, AppCategory.DEFAULT)
        }

        val category = categorizeApp(packageName)
        return when (category) {
            AppCategory.MESSAGING -> TonePrompt(buildMessagingPrompt(languageMode), category)
            AppCategory.FORMAL_WORK -> TonePrompt(buildFormalPrompt(languageMode), category)
            AppCategory.NOTES_CODE -> TonePrompt(buildNotesPrompt(languageMode), category)
            else -> TonePrompt(buildDefaultPrompt(languageMode, ""), category)
        }
    }

    private fun categorizeApp(packageName: String): AppCategory {
        return when {
            isMessagingApp(packageName) -> AppCategory.MESSAGING
            isFormalWorkApp(packageName) -> AppCategory.FORMAL_WORK
            isNotesCodeApp(packageName) -> AppCategory.NOTES_CODE
            else -> AppCategory.DEFAULT
        }
    }

    private fun isMessagingApp(packageName: String): Boolean {
        return packageName in setOf(
            "com.whatsapp", "com.whatsapp.w4b",
            "com.instagram.android",
            "org.telegram.messenger",
            "com.snapchat.android",
            "com.discord"
        )
    }

    private fun isFormalWorkApp(packageName: String): Boolean {
        return packageName in setOf(
            "com.google.android.gm",
            "com.microsoft.office.outlook",
            "com.linkedin.android",
            "com.slack"
        )
    }

    private fun isNotesCodeApp(packageName: String): Boolean {
        return packageName in setOf(
            "com.termux",
            "com.google.android.keep",
            "md.obsidian",
            "notion.id"
        )
    }

    private fun buildMessagingPrompt(languageMode: String): String {
        val languageHint = when (languageMode) {
            "HINGLISH" -> "Preserve natural Roman Hinglish (mixed Hindi/English in Latin script) as spoken. "
            "HINDI" -> "Output in Devanagari Hindi script. "
            "ENGLISH" -> "Output in English. "
            else -> ""
        }
        return """
            Clean filler words, stutters, and punctuation for casual messaging.
            $languageHint
            Keep it conversational and natural. Skip stiff trailing periods on short single-sentence chats.
            Preserve the user's exact meaning. Output ONLY the final cleaned text with zero commentary, quotes, or prefixes.
        """.trimIndent()
    }

    private fun buildFormalPrompt(languageMode: String): String {
        val languageHint = when (languageMode) {
            "HINGLISH" -> "Convert to polished English with proper grammar. "
            "HINDI" -> "Output in formal Devanagari Hindi. "
            "ENGLISH" -> "Output in formal English. "
            else -> ""
        }
        return """
            Clean filler words, stutters, and fix punctuation for professional communication.
            $languageHint
            Use polished grammar, clear formal punctuation, and clean sentence structure.
            Preserve the user's exact meaning. Output ONLY the final cleaned text with zero commentary, quotes, or prefixes.
        """.trimIndent()
    }

    private fun buildNotesPrompt(languageMode: String): String {
        val languageHint = when (languageMode) {
            "HINGLISH" -> "Preserve Roman Hinglish for technical terms. "
            "HINDI" -> "Output in Devanagari Hindi. "
            "ENGLISH" -> "Output in English. "
            else -> ""
        }
        return """
            Clean filler words and stutters for notes, code, or terminal input.
            $languageHint
            Keep it crisp, structured, and concise with technical phrasing.
            Preserve the user's exact meaning. Output ONLY the final cleaned text with zero commentary, quotes, or prefixes.
        """.trimIndent()
    }

    private fun buildDefaultPrompt(languageMode: String, customVocab: String): String {
        val languageHint = when (languageMode) {
            "HINGLISH" -> "Preserve natural Roman Hinglish (mixed Hindi/English in Latin script) as spoken. "
            "HINDI" -> "Output in Devanagari Hindi script. "
            "ENGLISH" -> "Output in English. "
            else -> ""
        }
        val vocabHint = if (customVocab.isNotBlank()) "Custom vocabulary to recognize: $customVocab. " else ""
        return """
            Clean filler words, stutters, and punctuation according to the tone rules.
            $languageHint
            $vocabHint
            Preserve the user's exact meaning and language script. Output ONLY the final cleaned text with zero commentary, quotes, or prefixes.
        """.trimIndent()
    }
}