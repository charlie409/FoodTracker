package com.charlie409.foodtracker.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.charlie409.foodtracker.data.IdentifiedFood
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class OnDeviceAi {
    private val generativeModel by lazy { Generation.getClient() }
    private val labeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.55f)
                .build(),
        )
    }

    suspend fun nanoStatus(): Int = withTimeoutOrNull(2_500) {
        runCatching { generativeModel.checkStatus() }.getOrDefault(FeatureStatus.UNAVAILABLE)
    } ?: FeatureStatus.UNAVAILABLE

    suspend fun nanoUsable(): Boolean = nanoStatus() == FeatureStatus.AVAILABLE

    suspend fun analyseWithNano(jpegBytes: ByteArray?, prompt: String): String {
        ensureNanoReady()
        val request = if (jpegBytes != null) {
            val bitmap = decode(jpegBytes)
            generateContentRequest(ImagePart(bitmap), TextPart(prompt)) {
                temperature = 0.2f
                candidateCount = 1
                maxOutputTokens = 512
            }
        } else {
            generateContentRequest(TextPart(prompt)) {
                temperature = 0.2f
                candidateCount = 1
                maxOutputTokens = 512
            }
        }
        val response = withTimeoutOrNull(12_000) { generativeModel.generateContent(request) }
            ?: error("On-device Gemini timed out")
        return response.candidates.firstOrNull()?.text?.takeIf { it.isNotBlank() }
            ?: error("On-device Gemini returned no text")
    }

    suspend fun labelFoods(jpegBytes: ByteArray): List<IdentifiedFood> {
        val bitmap = decode(jpegBytes)
        val labels = labeler.process(InputImage.fromBitmap(bitmap, 0)).await()
        val useful = labels
            .map { it.text.trim() to it.confidence }
            .filter { (text, _) -> text.isNotBlank() && text.lowercase() !in GENERIC_LABELS }
            .sortedByDescending { it.second }
        val chosen = useful.ifEmpty {
            labels.map { it.text.trim() to it.confidence }.filter { it.first.isNotBlank() }
        }
        return chosen.take(4).map { (name, _) ->
            IdentifiedFood(query = name, grams = 100.0, notes = "On-device label")
        }
    }

    private suspend fun ensureNanoReady() {
        when (nanoStatus()) {
            FeatureStatus.AVAILABLE -> return
            FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> {
                val finished = withTimeoutOrNull(8_000) {
                    generativeModel.download().collect { status ->
                        if (status is DownloadStatus.DownloadFailed) {
                            error("Gemini Nano download failed: ${status.e.message}")
                        }
                    }
                    true
                }
                if (finished != true || nanoStatus() != FeatureStatus.AVAILABLE) {
                    error("Gemini Nano is not ready yet. Try again after it finishes downloading.")
                }
            }
            else -> error("On-device Gemini Nano is not available on this phone.")
        }
    }

    private fun decode(jpegBytes: ByteArray): Bitmap =
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
            ?: error("Could not read the meal photo")

    companion object {
        private val GENERIC_LABELS = setOf(
            "food", "dish", "cuisine", "ingredient", "recipe", "meal",
            "tableware", "plate", "bowl", "kitchen", "produce", "fast food",
        )
    }
}
