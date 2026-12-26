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
    fun xai(): String = prefs.getString(XAI, "").orEmpty()
    fun openRouter(): String = prefs.getString(OPENROUTER, "").orEmpty()
    fun openRouterModel(): String = prefs.getString(OPENROUTER_MODEL, DEFAULT_OPENROUTER_MODEL).orEmpty()
        .ifBlank { DEFAULT_OPENROUTER_MODEL }
    fun preferredProvider(): String = prefs.getString(PROVIDER, PROVIDER_AUTO).orEmpty()
        .ifBlank { PROVIDER_AUTO }

    fun save(
        gemini: String,
        openAi: String,
        xai: String,
        openRouter: String,
        openRouterModel: String,
        preferredProvider: String,
    ) {
        prefs.edit()
            .putString(GEMINI, gemini.trim())
            .putString(OPENAI, openAi.trim())
            .putString(XAI, xai.trim())
            .putString(OPENROUTER, openRouter.trim())
            .putString(OPENROUTER_MODEL, openRouterModel.trim().ifBlank { DEFAULT_OPENROUTER_MODEL })
            .putString(PROVIDER, preferredProvider.ifBlank { PROVIDER_AUTO })
            .apply()
    }

    companion object {
        const val PROVIDER_AUTO = "auto"
        const val PROVIDER_GEMINI = "gemini"
        const val PROVIDER_OPENAI = "openai"
        const val PROVIDER_XAI = "xai"
        const val PROVIDER_OPENROUTER = "openrouter"
        const val PROVIDER_NANO = "nano"
        const val PROVIDER_LABELS = "labels"
        const val DEFAULT_OPENROUTER_MODEL = "google/gemini-2.5-flash"

        private const val GEMINI = "gemini"
        private const val OPENAI = "openai"
        private const val XAI = "xai"
        private const val OPENROUTER = "openrouter"
        private const val OPENROUTER_MODEL = "openrouter_model"
        private const val PROVIDER = "preferred_provider"
    }
}
