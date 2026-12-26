package com.charlie409.foodtracker.data

object MealParser {
    private val gramsRegex = Regex(
        """(?i)(\d+(?:\.\d+)?)\s*(kg|g|grams?|ml|millilitres?|milliliters?|l|litres?|liters?)\b""",
    )
    private val measureRegex = Regex(
        """(?i)\b(?:(\d+(?:\.\d+)?)|(""" + NUMBER_WORDS + """))?\s*(cups?|mugs?|glasses?|teaspoons?|tsp|tablespoons?|tbsp|splash(?:es)?|dash(?:es)?|slices?|handfuls?)\b(?:\s+of)?""",
    )

    fun parse(text: String): List<IdentifiedFood> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return emptyList()
        val parts = cleaned
            .split(Regex("""(?i)\s*(?:,|;|\band\b|\bwith\b|\bplus\b|\+)\s*"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val meal = parts.joinToString(" ").lowercase()
        return parts.map { part ->
            val gramsMatch = gramsRegex.find(part)
            val measureMatch = if (gramsMatch == null) measureRegex.find(part) else null
            val query = cleanQuery(
                part
                    .replace(gramsRegex, " ")
                    .replace(measureRegex, " ")
                    .replace(Regex("""(?i)\b\d+(?:\.\d+)?\b"""), " "),
            ).ifBlank { cleanQuery(part).ifBlank { part } }
            val grams = when {
                gramsMatch != null -> toGrams(gramsMatch.groupValues[1].toDouble(), gramsMatch.groupValues[2])
                measureMatch != null -> measureGrams(measureMatch, query, meal)
                else -> defaultPortion(query.ifBlank { part }, meal)
            }
            IdentifiedFood(query = query, grams = grams)
        }
    }

    fun portionHint(grams: Double, foodName: String): String {
        val rounded = if (grams >= 10) grams.toInt().toString() else "%.1f".format(grams)
        val name = foodName.lowercase()
        val household = when {
            grams in 220.0..260.0 && isDrink(name) -> "about 1 cup"
            grams in 25.0..40.0 && "milk" in name -> "about a splash"
            grams in 4.0..6.0 && "sugar" in name -> "about 1 teaspoon"
            grams in 14.0..16.0 -> "about 1 tablespoon"
            else -> null
        }
        return if (household != null) "$rounded g · $household" else "$rounded g"
    }

    private fun measureGrams(match: MatchResult, query: String, meal: String): Double {
        val count = match.groupValues[1].toDoubleOrNull()
            ?: wordNumber(match.groupValues[2])
            ?: 1.0
        val unit = match.groupValues[3].lowercase()
        val each = when {
            unit.startsWith("cup") || unit.startsWith("mug") || unit.startsWith("glass") -> 240.0
            unit.startsWith("tablespoon") || unit == "tbsp" -> 15.0
            unit.startsWith("teaspoon") || unit == "tsp" -> 5.0
            unit.startsWith("splash") -> 30.0
            unit.startsWith("dash") -> 1.0
            unit.startsWith("slice") -> if ("bread" in query || "toast" in query) 36.0 else 30.0
            unit.startsWith("handful") -> 30.0
            else -> defaultPortion(query, meal)
        }
        return count * each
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
            .replace(Regex("""(?i)\b(?:$NUMBER_WORDS)\b"""), " ")
            .replace(Regex("""(?i)\b(?:cups?|mugs?|glasses?|bowls?|portions?|servings?|teaspoons?|tsp|tablespoons?|tbsp|splash(?:es)?|dash(?:es)?)\s+of\b"""), " ")
            .replace(Regex("""(?i)\b(?:a|an|the|of|some)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun defaultPortion(food: String, meal: String): Double {
        val lower = food.lowercase()
        val coffeeMeal = listOf("coffee", "tea", "latte").any { it in meal }
        return when {
            "egg" in lower -> 60.0
            "bread" in lower || "toast" in lower -> 36.0
            "banana" in lower -> 120.0
            "apple" in lower -> 150.0
            "sugar" in lower -> 5.0
            "butter" in lower || "spread" in lower -> 10.0
            "milk" in lower && coffeeMeal -> 30.0
            "milk" in lower -> 200.0
            isDrink(lower) -> 240.0
            "porridge" in lower || "cereal" in lower -> 40.0
            else -> 100.0
        }
    }

    private fun isDrink(name: String): Boolean =
        listOf("coffee", "tea", "milk", "juice", "drink", "water", "latte").any { it in name }

    private fun wordNumber(raw: String): Double? = when (raw.lowercase()) {
        "a", "an", "one" -> 1.0
        "two" -> 2.0
        "three" -> 3.0
        "four" -> 4.0
        "half" -> 0.5
        else -> null
    }

    private const val NUMBER_WORDS = "a|an|one|two|three|four|half"
}
