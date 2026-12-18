package com.voxflow.app.core

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

class PrefsStore(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("voxflow_prefs", Context.MODE_PRIVATE)

    var languageMode: String
        get() = prefs.getString("languageMode", "HINGLISH") ?: "HINGLISH"
        set(value) = prefs.edit().putString("languageMode", value).apply()

    var cleanupEnabled: Boolean
        get() = prefs.getBoolean("cleanupEnabled", true)
        set(value) = prefs.edit().putBoolean("cleanupEnabled", value).apply()

    var customVocab: String
        get() = prefs.getString("customVocab", "") ?: ""
        set(value) = prefs.edit().putString("customVocab", value).apply()

    var primaryModel: String
        get() = prefs.getString("primaryModel", "whisper-large-v3-turbo") ?: "whisper-large-v3-turbo"
        set(value) = prefs.edit().putString("primaryModel", value).apply()

    var fallbackModel: String
        get() = prefs.getString("fallbackModel", "whisper-large-v3") ?: "whisper-large-v3"
        set(value) = prefs.edit().putString("fallbackModel", value).apply()

    var cleanupModel: String
        get() = prefs.getString("cleanupModel", "llama-3.1-8b-instant") ?: "llama-3.1-8b-instant"
        set(value) = prefs.edit().putString("cleanupModel", value).apply()

    var appToneEnabled: Boolean
        get() = prefs.getBoolean("appToneEnabled", true)
        set(value) = prefs.edit().putBoolean("appToneEnabled", value).apply()

    var customAppTones: Map<String, String>
        get() {
            val json = prefs.getString("customAppTones", "{}") ?: "{}"
            val obj = JSONObject(json)
            val map = mutableMapOf<String, String>()
            obj.keys().forEach { key -> map[key] = obj.getString(key) }
            return map
        }
        set(value) {
            val obj = JSONObject()
            value.forEach { (key, v) -> obj.put(key, v) }
            prefs.edit().putString("customAppTones", obj.toString()).apply()
        }

    var savedBubbleEdge: String
        get() = prefs.getString("savedBubbleEdge", "RIGHT") ?: "RIGHT"
        set(value) = prefs.edit().putString("savedBubbleEdge", value).apply()

    var savedBubbleYRatio: Float
        get() = prefs.getFloat("savedBubbleYRatio", 0.5f)
        set(value) = prefs.edit().putFloat("savedBubbleYRatio", value).apply()

    var onboardingComplete: Boolean
        get() = prefs.getBoolean("onboardingComplete", false)
        set(value) = prefs.edit().putBoolean("onboardingComplete", value).apply()
}