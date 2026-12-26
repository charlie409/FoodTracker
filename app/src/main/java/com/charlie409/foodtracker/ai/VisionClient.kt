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
    private val xaiKey: String = BuildConfig.XAI_API_KEY,
    private val openRouterKey: String = BuildConfig.OPENROUTER_API_KEY,
    private val extraGeminiKey: String = "",
    private val extraOpenAiKey: String = "",
    private val extraXaiKey: String = "",
    private val extraOpenRouterKey: String = "",
    private val openRouterModel: String = BuildConfig.OPENROUTER_MODEL.ifBlank {
        ApiKeyStore.DEFAULT_OPENROUTER_MODEL
    },
    private val preferredProvider: String = ApiKeyStore.PROVIDER_AUTO,
    private val onDevice: OnDeviceAi? = null,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val media = "application/json; charset=utf-8".toMediaType()

    fun hasKey(): Boolean = availableProviders().isNotEmpty()

    suspend fun canAnalysePhoto(): Boolean =
        hasKey() || onDevice != null

    fun missingKeyMessage(): String =
        "No cloud AI key is set. Photo logging can still use on-device Gemini Nano or free ML Kit labels. " +
            "Add GEMINI_API_KEY, OPENAI_API_KEY, XAI_API_KEY, or OPENROUTER_API_KEY in Settings for cloud models."

    suspend fun analysePhoto(jpegBytes: ByteArray, hint: String? = null): List<IdentifiedFood> {
        val prompt = buildString {
            append("Identify each food on this plate. Estimate edible grams for each item. ")
            append("Reply with JSON only: {\"items\":[{\"name\":\"...\",\"grams\":123}]}. ")
            append("Use UK food names where possible. If a drink is visible, include millilitres as grams. ")
            if (!hint.isNullOrBlank()) append("User hint: ").append(hint)
        }
        val provider = selectedProvider()
        if (provider == ApiKeyStore.PROVIDER_LABELS || (provider == null && onDevice != null && preferredProvider == ApiKeyStore.PROVIDER_LABELS)) {
            return onDevice?.labelFoods(jpegBytes).orEmpty().ifEmpty { error("No foods recognised in that photo.") }
        }
        if (provider == ApiKeyStore.PROVIDER_NANO || (provider == null && preferredWantsNano())) {
            val nano = onDevice ?: error("On-device Gemini is not initialised.")
            val parsed = runCatching { parseItems(nano.analyseWithNano(jpegBytes, prompt)) }.getOrDefault(emptyList())
            return parsed.ifEmpty { nano.labelFoods(jpegBytes) }
                .ifEmpty { error("No foods recognised in that photo.") }
        }
        if (provider != null) {
            return parseItems(completeCloud(prompt, jpegBytes, provider))
        }
        val nano = onDevice
        if (nano != null && nano.nanoUsable()) {
            return runCatching { parseItems(nano.analyseWithNano(jpegBytes, prompt)) }
                .getOrElse { nano.labelFoods(jpegBytes) }
                .ifEmpty { nano.labelFoods(jpegBytes) }
        }
        if (nano != null) {
            return nano.labelFoods(jpegBytes).ifEmpty { error("No foods recognised in that photo.") }
        }
        error(missingKeyMessage())
    }

    suspend fun parseMealText(description: String): List<IdentifiedFood> {
        val prompt =
            "Parse this meal description into foods and estimated grams. JSON only: " +
                "{\"items\":[{\"name\":\"...\",\"grams\":123}]}. Description: $description"
        val provider = selectedProvider()
        // Voice matching must stay responsive. Auto uses the local parser unless a
        // cloud key is configured. Nano is used only when the user explicitly picks it,
        // and only if the model is already on the phone.
        if (provider != null && provider != ApiKeyStore.PROVIDER_LABELS && provider != ApiKeyStore.PROVIDER_NANO) {
            return runCatching { parseItems(completeCloud(prompt, jpegBytes = null, provider)) }
                .getOrDefault(emptyList())
        }
        val nano = onDevice
        if (nano != null && provider == ApiKeyStore.PROVIDER_NANO && nano.nanoUsable()) {
            return runCatching { parseItems(nano.analyseWithNano(null, prompt)) }.getOrDefault(emptyList())
        }
        return emptyList()
    }

    private fun preferredWantsNano(): Boolean {
        val preferred = preferredProvider.trim().lowercase()
        return preferred == ApiKeyStore.PROVIDER_NANO || preferred == ApiKeyStore.PROVIDER_AUTO || preferred.isBlank()
    }

    private fun completeCloud(prompt: String, jpegBytes: ByteArray?, provider: String): String {
        return when (provider) {
            ApiKeyStore.PROVIDER_GEMINI -> callGemini(prompt, jpegBytes)
            ApiKeyStore.PROVIDER_OPENAI -> callChatCompletions(
                label = "OpenAI",
                url = "https://api.openai.com/v1/chat/completions",
                apiKey = resolvedOpenAi(),
                model = "gpt-4o-mini",
                prompt = prompt,
                jpegBytes = jpegBytes,
            )
            ApiKeyStore.PROVIDER_XAI -> callXai(prompt, jpegBytes)
            ApiKeyStore.PROVIDER_OPENROUTER -> callChatCompletions(
                label = "OpenRouter",
                url = "https://openrouter.ai/api/v1/chat/completions",
                apiKey = resolvedOpenRouter(),
                model = openRouterModel.ifBlank { ApiKeyStore.DEFAULT_OPENROUTER_MODEL },
                prompt = prompt,
                jpegBytes = jpegBytes,
                extraHeaders = mapOf(
                    "HTTP-Referer" to "https://github.com/charlie409/FoodTracker",
                    "X-Title" to "FoodTracker",
                    "X-OpenRouter-Title" to "FoodTracker",
                ),
            )
            else -> error(missingKeyMessage())
        }
    }

    private fun selectedProvider(): String? {
        val preferred = preferredProvider.trim().lowercase()
        if (preferred == ApiKeyStore.PROVIDER_NANO || preferred == ApiKeyStore.PROVIDER_LABELS) {
            return preferred
        }
        val available = availableProviders()
        if (preferred.isNotBlank() && preferred != ApiKeyStore.PROVIDER_AUTO && preferred in available) {
            return preferred
        }
        return available.firstOrNull()
    }

    private fun availableProviders(): List<String> = buildList {
        if (resolvedGemini().isNotBlank()) add(ApiKeyStore.PROVIDER_GEMINI)
        if (resolvedOpenAi().isNotBlank()) add(ApiKeyStore.PROVIDER_OPENAI)
        if (resolvedXai().isNotBlank()) add(ApiKeyStore.PROVIDER_XAI)
        if (resolvedOpenRouter().isNotBlank()) add(ApiKeyStore.PROVIDER_OPENROUTER)
    }

    private fun resolvedGemini() = extraGeminiKey.ifBlank { geminiKey }
    private fun resolvedOpenAi() = extraOpenAiKey.ifBlank { openAiKey }
    private fun resolvedXai() = extraXaiKey.ifBlank { xaiKey }
    private fun resolvedOpenRouter() = extraOpenRouterKey.ifBlank { openRouterKey }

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

    private fun callXai(prompt: String, jpegBytes: ByteArray?): String {
        val models = listOf("grok-4.7", "grok-4", "grok-2-vision-1212")
        val bases = listOf("https://api.x.ai/v1", "https://api.grok.com/v1")
        var lastError = "xAI request failed"
        for (base in bases) {
            for (model in models) {
                try {
                    return callChatCompletions(
                        label = "xAI",
                        url = "$base/chat/completions",
                        apiKey = resolvedXai(),
                        model = model,
                        prompt = prompt,
                        jpegBytes = jpegBytes,
                    )
                } catch (e: Exception) {
                    lastError = e.message ?: lastError
                }
            }
        }
        error(lastError)
    }

    private fun callChatCompletions(
        label: String,
        url: String,
        apiKey: String,
        model: String,
        prompt: String,
        jpegBytes: ByteArray?,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String {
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
            """{"model":${json.encodeToString(kotlinx.serialization.serializer<String>(), model)},"temperature":0.2,"messages":[{"role":"user","content":$content}]}"""
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(body.toRequestBody(media))
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("$label request failed (${response.code}): $raw")
            val root = json.parseToJsonElement(raw).jsonObject
            val contentEl = root["choices"]?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")
            val text = when (contentEl) {
                is kotlinx.serialization.json.JsonPrimitive -> contentEl.contentOrNull
                is JsonArray -> contentEl.mapNotNull {
                    it.jsonObject["text"]?.jsonPrimitive?.contentOrNull
                }.joinToString("\n")
                else -> contentEl?.jsonPrimitive?.contentOrNull
            }
            return text?.takeIf { it.isNotBlank() } ?: error("$label returned no text")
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
