package com.charlie409.foodtracker.data

import com.charlie409.foodtracker.BuildConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class OpenFoodFactsClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun productByBarcode(barcode: String): FoodItem? {
        val url = "https://world.openfoodfacts.org/api/v2/product/${barcode.trim()}.json"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter(
                "fields",
                "code,product_name,product_name_en,brands,serving_size,serving_quantity,quantity,nutriments,categories_tags,countries_tags",
            )
            .build()
        val body = get(url.toString()) ?: return null
        val root = json.parseToJsonElement(body).jsonObject
        val status = root["status"]?.jsonPrimitive?.contentOrNull
        if (status != "1" && status != "success") {
            val statusVerbose = root["status_verbose"]?.jsonPrimitive?.contentOrNull
            if (root["product"] == null) return null
            if (statusVerbose?.contains("not found", ignoreCase = true) == true) return null
        }
        val product = root["product"]?.jsonObject ?: return null
        return product.toFoodItem()
    }

    fun search(query: String, limit: Int = 20): List<FoodItem> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val url = "https://search.openfoodfacts.org/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$q countries_tags:\"en:united-kingdom\"")
            .addQueryParameter("page_size", limit.toString())
            .addQueryParameter("langs", "en")
            .build()
        val body = get(url.toString()) ?: return emptyList()
        val root = json.parseToJsonElement(body).jsonObject
        val hits = root["hits"]?.jsonArray ?: return emptyList()
        return hits.mapNotNull { it.jsonObject.toFoodItem() }
            .ifEmpty {
                // Retry without the UK filter if nothing matched.
                val fallback = "https://search.openfoodfacts.org/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", q)
                    .addQueryParameter("page_size", limit.toString())
                    .addQueryParameter("langs", "en")
                    .build()
                val fallbackBody = get(fallback.toString()) ?: return emptyList()
                json.parseToJsonElement(fallbackBody).jsonObject["hits"]?.jsonArray
                    ?.mapNotNull { it.jsonObject.toFoodItem() }
                    .orEmpty()
            }
    }

    private fun get(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BuildConfig.OFF_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }
}

internal fun JsonObject.toFoodItem(): FoodItem? {
    val code = this["code"]?.jsonPrimitive?.contentOrNull ?: return null
    val name = sequenceOf("product_name_en", "product_name", "generic_name_en", "generic_name")
        .mapNotNull { this[it]?.jsonPrimitive?.contentOrNull?.takeIf { n -> n.isNotBlank() } }
        .firstOrNull() ?: return null
    val brands = when (val b = this["brands"]) {
        is kotlinx.serialization.json.JsonArray -> b.mapNotNull { it.jsonPrimitive.contentOrNull }.joinToString(", ")
        else -> b?.jsonPrimitive?.contentOrNull
    }?.takeIf { it.isNotBlank() }
    val nutriments = this["nutriments"]?.jsonObject
    val per100 = NutrientsPer100g(
        kcal = nutriments.num("energy-kcal_100g") ?: nutriments.num("energy-kcal"),
        protein = nutriments.num("proteins_100g"),
        fat = nutriments.num("fat_100g"),
        carb = nutriments.num("carbohydrates_100g"),
        sugars = nutriments.num("sugars_100g"),
        fibre = nutriments.num("fiber_100g"),
        satFat = nutriments.num("saturated-fat_100g"),
        monoFat = nutriments.num("monounsaturated-fat_100g"),
        polyFat = nutriments.num("polyunsaturated-fat_100g"),
        transFat = nutriments.num("trans-fat_100g"),
        cholesterolMg = nutriments.num("cholesterol_100g")?.times(1000.0),
        sodiumMg = nutriments.num("sodium_100g")?.times(1000.0)
            ?: nutriments.num("salt_100g")?.times(400.0),
        potassiumMg = nutriments.num("potassium_100g")?.times(1000.0),
        calciumMg = nutriments.num("calcium_100g")?.times(1000.0),
        magnesiumMg = nutriments.num("magnesium_100g")?.times(1000.0),
        phosphorusMg = nutriments.num("phosphorus_100g")?.times(1000.0),
        ironMg = nutriments.num("iron_100g")?.times(1000.0),
        zincMg = nutriments.num("zinc_100g")?.times(1000.0),
        vitaminCMg = nutriments.num("vitamin-c_100g")?.times(1000.0),
        vitaminDUg = nutriments.num("vitamin-d_100g")?.times(1_000_000.0),
        caffeineMg = nutriments.num("caffeine_100g")?.times(1000.0),
    )
    val servingQty = this["serving_quantity"]?.jsonPrimitive?.doubleOrNull
        ?: this["serving_quantity"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
    val servingSize = this["serving_size"]?.jsonPrimitive?.contentOrNull
    val quantity = this["quantity"]?.jsonPrimitive?.contentOrNull
    val categories = this["categories_tags"]?.let { el ->
        runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrDefault(emptyList())
    }.orEmpty()
    val drink = categories.any { it.contains("beverage") || it.contains("drink") } ||
        name.contains("juice", true) || name.contains("drink", true)
    return FoodItem(
        id = "off:$code",
        name = name,
        brand = brands,
        barcode = code,
        source = FoodSource.OPEN_FOOD_FACTS,
        per100g = per100,
        servingGrams = servingQty ?: 100.0,
        servingLabel = servingSize ?: "100 g",
        quantityLabel = quantity,
        isDrink = drink,
    )
}

private fun JsonObject?.num(key: String): Double? {
    if (this == null) return null
    val el = this[key] ?: return null
    return el.jsonPrimitive.doubleOrNull ?: el.jsonPrimitive.contentOrNull?.toDoubleOrNull()
}
