package com.charlie409.foodtracker.data

import android.content.Context
import kotlinx.serialization.json.Json
import java.util.zip.GZIPInputStream

class CofidRepository(context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val foods: List<FoodItem> by lazy {
        // AGP unpacks .gz assets, so the packaged file is cofid.json.
        val names = context.assets.list("")?.toSet().orEmpty()
        val text = if ("cofid.json" in names) {
            context.assets.open("cofid.json").bufferedReader().use { it.readText() }
        } else {
            context.assets.open("cofid.json.gz").use { raw ->
                GZIPInputStream(raw).bufferedReader().use { it.readText() }
            }
        }
        json.decodeFromString(CofidFile.serializer(), text).foods.map { it.toFoodItem() }
    }

    fun all(): List<FoodItem> = foods

    fun search(query: String, limit: Int = 40): List<FoodItem> {
        val q = normalizeQuery(query)
        if (q.isEmpty()) return emptyList()
        val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() && it !in STOP_WORDS }
        return foods.asSequence()
            .map { food -> food to score(food.name.lowercase(), q, tokens) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
            .toList()
    }

    fun bestMatch(query: String): FoodItem? = search(query, limit = 1).firstOrNull()

    companion object {
        fun score(name: String, query: String, tokens: List<String>): Int {
            if (name == query) return 1000
            var score = 0
            if (name.startsWith(query)) score += 400
            if (name.contains(query)) score += 200
            tokens.forEach { token ->
                when {
                    name.split(Regex("[^a-z0-9]+")).any { it == token } -> score += 80
                    name.contains(token) -> score += 40
                    else -> return 0
                }
            }
            score -= (name.length - query.length).coerceAtLeast(0) / 8
            if (query == "coffee" && "infusion" in name && "average" in name && "milk" !in name) score += 120
            if (query == "milk" && name.startsWith("milk, whole") && "dried" !in name) score += 80
            if (query == "sugar" && name.startsWith("sugar, white")) score += 80
            return score
        }

        fun normalizeQuery(query: String): String =
            query.trim().lowercase()
                .replace(Regex("""\b(?:a|an|the|one|two|cup|mug|glass)\b"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()

        private val STOP_WORDS = setOf("a", "an", "the", "one", "of", "with")
    }
}
