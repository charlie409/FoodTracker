package com.charlie409.foodtracker.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RecentStore(context: Context) {
    private val prefs = context.getSharedPreferences("recent_foods", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): List<RecentFood> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<RecentFood>>(raw) }.getOrDefault(emptyList())
    }

    fun remember(food: FoodItem, grams: Double) {
        val next = (listOf(RecentFood(food, grams, System.currentTimeMillis())) + load())
            .distinctBy { it.food.id }
            .take(12)
        prefs.edit().putString(KEY, json.encodeToString(next)).apply()
    }

    companion object {
        private const val KEY = "items"
    }
}
