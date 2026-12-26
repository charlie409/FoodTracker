package com.charlie409.foodtracker.data

object MealParser {
    private val gramsRegex = Regex(
        """(?i)(\d+(?:\.\d+)?)\s*(kg|g|grams?|ml|millilitres?|milliliters?|l|litres?|liters?)\b""",
    )
    private val countRegex = Regex(
        """(?i)\b(\d+(?:\.\d+)?)\s*(?:x|×)?\s*(slices?|pieces?|eggs?|rashers?|tbsp|tablespoons?|tsp|teaspoons?|cups?|handfuls?|medium|large|small)?\b""",
    )

    fun parse(text: String): List<IdentifiedFood> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return emptyList()
        val parts = cleaned
            .split(Regex("""(?i)\s*(?:,|;|\band\b|\bwith\b|\bplus\b|\+)\s*"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        return parts.map { part ->
            val gramsMatch = gramsRegex.find(part)
            val grams = when {
                gramsMatch != null -> toGrams(gramsMatch.groupValues[1].toDouble(), gramsMatch.groupValues[2])
                else -> defaultPortion(part)
            }
            val query = cleanQuery(
                part
                    .replace(gramsRegex, " ")
                    .replace(Regex("""(?i)\b\d+(?:\.\d+)?\b"""), " "),
            ).ifBlank { part }
            IdentifiedFood(query = query, grams = grams)
        }
    }

    private fun toGrams(value: Double, unit: String): Double {
        val u = unit.lowercase()
        return when {
            u.startsWith("kg") -> value * 1000.0
            u == "l" || u.startsWith("lit") -> value * 1000.0
            else -> value
        }
    }

    private fun cleanQuery(raw: String): String {
        return raw
            .replace(Regex("""(?i)\b(?:cups?|mugs?|glasses?|bowls?|portions?|servings?)\s+of\b"""), " ")
            .replace(Regex("""(?i)\b(?:a|an|the|of|some)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun defaultPortion(part: String): Double {
        val lower = part.lowercase()
        return when {
            "egg" in lower -> 60.0
            "slice" in lower && "bread" in lower -> 36.0
            "banana" in lower -> 120.0
            "apple" in lower -> 150.0
            "tbsp" in lower || "tablespoon" in lower -> 15.0
            "tsp" in lower || "teaspoon" in lower -> 5.0
            "cup" in lower -> 240.0
            else -> 100.0
        }
    }
}
