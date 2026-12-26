package com.charlie409.foodtracker.data

class FoodSearchService(
    private val cofid: CofidRepository,
    private val off: OpenFoodFactsClient,
) {
    fun search(query: String): List<FoodItem> {
        val generic = cofid.search(query, limit = 25)
        val branded = runCatching { off.search(query, limit = 20) }.getOrDefault(emptyList())
        val seen = mutableSetOf<String>()
        return (generic + branded).filter { seen.add(it.id) }
    }

    fun byBarcode(barcode: String): FoodItem? = off.productByBarcode(barcode)

    fun resolveIdentified(items: List<IdentifiedFood>): List<LoggedPortion> {
        return items.map { identified ->
            val match = cofid.bestMatch(identified.query)
                ?: runCatching { off.search(identified.query, limit = 1).firstOrNull() }.getOrNull()
                ?: FoodItem(
                    id = "custom:${identified.query}",
                    name = identified.query.replaceFirstChar { it.uppercase() },
                    source = FoodSource.CUSTOM,
                    per100g = NutrientsPer100g(),
                    servingGrams = identified.grams,
                    servingLabel = "${identified.grams.toInt()} g",
                )
            LoggedPortion(
                food = match,
                grams = identified.grams.coerceIn(1.0, 5000.0),
                mealType = MealKind.SNACK,
            )
        }
    }
}
