package com.charlie409.foodtracker.ai

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class ApiKeyStore(context: Context) {
    private val prefs = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "foodtracker_keys",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse {
        context.getSharedPreferences("foodtracker_keys_fallback", Context.MODE_PRIVATE)
    }

    fun gemini(): String = prefs.getString(GEMINI, "").orEmpty()
    fun openAi(): String = prefs.getString(OPENAI, "").orEmpty()

    fun save(gemini: String, openAi: String) {
        prefs.edit()
            .putString(GEMINI, gemini.trim())
            .putString(OPENAI, openAi.trim())
            .apply()
    }

    companion object {
        private const val GEMINI = "gemini"
        private const val OPENAI = "openai"
    }
}
