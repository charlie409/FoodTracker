package com.charlie409.foodtracker.ai

import android.util.Base64
import com.charlie409.foodtracker.BuildConfig
import com.charlie409.foodtracker.data.IdentifiedFood
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class VisionClient(
    private val geminiKey: String = BuildConfig.GEMINI_API_KEY,
    private val openAiKey: String = BuildConfig.OPENAI_API_KEY,
    private val extraGeminiKey: String = "",
    private val extraOpenAiKey: String = "",
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val media = "application/json; charset=utf-8".toMediaType()

    fun hasKey(): Boolean = resolvedGemini().isNotBlank() || resolvedOpenAi().isNotBlank()

    fun missingKeyMessage(): String =
        "Photo and richer voice meal parsing need GEMINI_API_KEY or OPENAI_API_KEY. " +
            "Add one in Settings, or rebuild with that environment variable. Barcode, search, and on-device speech still work."

    fun analysePhoto(jpegBytes: ByteArray, hint: String? = null): List<IdentifiedFood> {
        val prompt = buildString {
            append("Identify each food on this plate. Estimate edible grams for each item. ")
            append("Reply with JSON only: {\"items\":[{\"name\":\"...\",\"grams\":123}]}. ")
            append("Use UK food names where possible. If a drink is visible, include millilitres as grams. ")
            if (!hint.isNullOrBlank()) append("User hint: ").append(hint)
        }
        val text = if (resolvedGemini().isNotBlank()) {
            callGemini(prompt, jpegBytes)
        } else if (resolvedOpenAi().isNotBlank()) {
            callOpenAi(prompt, jpegBytes)
        } else {
            error(missingKeyMessage())
        }
        return parseItems(text)
    }

    fun parseMealText(description: String): List<IdentifiedFood> {
        if (!hasKey()) return emptyList()
        val prompt =
            "Parse this meal description into foods and estimated grams. JSON only: " +
                "{\"items\":[{\"name\":\"...\",\"grams\":123}]}. Description: $description"
        val text = if (resolvedGemini().isNotBlank()) {
            callGemini(prompt, jpegBytes = null)
        } else {
            callOpenAi(prompt, jpegBytes = null)
        }
        return parseItems(text)
    }

    private fun resolvedGemini() = extraGeminiKey.ifBlank { geminiKey }
    private fun resolvedOpenAi() = extraOpenAiKey.ifBlank { openAiKey }

    private fun callGemini(prompt: String, jpegBytes: ByteArray?): String {
        val parts = buildString {
            append("[{\"text\":")
            append(json.encodeToString(kotlinx.serialization.serializer<String>(), prompt))
            append("}")
            if (jpegBytes != null) {
                val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                append(",{\"inline_data\":{\"mime_type\":\"image/jpeg\",\"data\":\"")
                append(b64)
                append("\"}}")
            }
            append("]")
        }
        val body = """{"contents":[{"parts":$parts}],"generationConfig":{"temperature":0.2}}"""
        val models = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-flash-latest")
        var lastError = "Gemini request failed"
        for (model in models) {
            val url =
                "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=${resolvedGemini()}"
            val request = Request.Builder().url(url).post(body.toRequestBody(media)).build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    lastError = "Gemini $model failed (${response.code}): $raw"
                    return@use
                }
                val root = json.parseToJsonElement(raw).jsonObject
                val text = root["candidates"]?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.contentOrNull
                if (!text.isNullOrBlank()) return text
                lastError = "Gemini $model returned no text"
            }
        }
        error(lastError)
    }

    private fun callOpenAi(prompt: String, jpegBytes: ByteArray?): String {
        val content = buildString {
            append("[{\"type\":\"text\",\"text\":")
            append(json.encodeToString(kotlinx.serialization.serializer<String>(), prompt))
            append("}")
            if (jpegBytes != null) {
                val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                append(",{\"type\":\"image_url\",\"image_url\":{\"url\":\"data:image/jpeg;base64,")
                append(b64)
                append("\"}}")
            }
            append("]")
        }
        val body =
            """{"model":"gpt-4o-mini","temperature":0.2,"messages":[{"role":"user","content":$content}]}"""
        val request = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .header("Authorization", "Bearer ${resolvedOpenAi()}")
            .post(body.toRequestBody(media))
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("OpenAI request failed (${response.code}): $raw")
            val root = json.parseToJsonElement(raw).jsonObject
            return root["choices"]?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
                ?: error("OpenAI returned no text")
        }
    }

    internal fun parseItems(raw: String): List<IdentifiedFood> {
        val jsonText = extractJson(raw)
        val root = json.parseToJsonElement(jsonText)
        val items: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> root["items"]?.jsonArray ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        return items.mapNotNull { el ->
            val obj = el.jsonObject
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val grams = obj["grams"]?.jsonPrimitive?.doubleOrNull
                ?: obj["grams"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                ?: 100.0
            IdentifiedFood(query = name, grams = grams.coerceIn(1.0, 5000.0))
        }
    }

    private fun extractJson(raw: String): String {
        val trimmed = raw.trim()
        val startObj = trimmed.indexOf('{')
        val startArr = trimmed.indexOf('[')
        val start = listOf(startObj, startArr).filter { it >= 0 }.minOrNull() ?: return trimmed
        val end = maxOf(trimmed.lastIndexOf('}'), trimmed.lastIndexOf(']'))
        return if (end > start) trimmed.substring(start, end + 1) else trimmed
    }
}
