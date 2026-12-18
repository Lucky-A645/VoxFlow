package com.voxflow.app.core

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class KeystoreVault(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("voxflow_vault", Context.MODE_PRIVATE)
    private val KEY_ALIAS = "voxflow_groq_key"
    private val PREFS_CIPHERTEXT = "encrypted_key"
    private val PREFS_IV = "encryption_iv"
    private val ANDROID_KEY_STORE = "AndroidKeyStore"

    init {
        ensureKeyExists()
    }

    private fun ensureKeyExists() {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
            val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        }
    }

    fun saveApiKey(apiKey: String): Boolean {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            val secretKey = keyStore.getKey(KEY_ALIAS, null) as SecretKey

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val ciphertext = cipher.doFinal(apiKey.toByteArray(StandardCharsets.UTF_8))
            val iv = cipher.iv

            prefs.edit()
                .putString(PREFS_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .putString(PREFS_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
            true
        } catch (e: Exception) {
            false
        }
    }

    fun getApiKey(): String? {
        return try {
            val ciphertextB64 = prefs.getString(PREFS_CIPHERTEXT, null)
            val ivB64 = prefs.getString(PREFS_IV, null)
            if (ciphertextB64 == null || ivB64 == null) return null

            val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            val secretKey = keyStore.getKey(KEY_ALIAS, null) as SecretKey

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val spec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
            val ciphertext = Base64.decode(ciphertextB64, Base64.NO_WRAP)
            val plaintext = cipher.doFinal(ciphertext)
            String(plaintext, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    fun deleteApiKey(): Boolean {
        return try {
            prefs.edit().remove(PREFS_CIPHERTEXT).remove(PREFS_IV).apply()
            val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            keyStore.deleteEntry(KEY_ALIAS)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun hasApiKey(): Boolean = prefs.contains(PREFS_CIPHERTEXT)
}