package com.charlie409.foodtracker

import com.charlie409.foodtracker.ai.VisionClient
import com.charlie409.foodtracker.data.CofidRepository
import com.charlie409.foodtracker.data.MealParser
import com.charlie409.foodtracker.data.NutrientsPer100g
import com.charlie409.foodtracker.data.scale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NutrientMathTest {
    @Test
    fun scalesPerHundredGramsToPortion() {
        val banana = NutrientsPer100g(kcal = 81.0, protein = 1.2, carb = 20.3, fat = 0.1, sodiumMg = 1.0)
        val scaled = banana.scale(120.0)
        assertEquals(97.2, scaled.kcal!!, 0.001)
        assertEquals(1.44, scaled.proteinG!!, 0.001)
        assertEquals(24.36, scaled.carbG!!, 0.001)
        assertEquals(0.0012, scaled.sodiumG!!, 0.0000001)
    }

    @Test
    fun parsesSpokenMealWithGrams() {
        val items = MealParser.parse("150g porridge and a banana")
        assertEquals(2, items.size)
        assertEquals(150.0, items[0].grams, 0.0)
        assertTrue(items[0].query.contains("porridge"))
        assertTrue(items[1].query.contains("banana"))
        assertEquals(120.0, items[1].grams, 0.0)
    }

    @Test
    fun parsesCoffeePhraseWithoutFillerWords() {
        val items = MealParser.parse("1 cup of coffee with milk and sugar")
        assertEquals(listOf("coffee", "milk", "sugar"), items.map { it.query })
        assertEquals(240.0, items[0].grams, 0.0)
        assertEquals(30.0, items[1].grams, 0.0)
        assertEquals(5.0, items[2].grams, 0.0)
    }

    @Test
    fun parsesSpokenOneCoffeeWithMilkAndSugar() {
        val items = MealParser.parse("one coffee with sugar and milk")
        assertEquals(listOf("coffee", "sugar", "milk"), items.map { it.query })
        assertEquals(240.0, items[0].grams, 0.0)
        assertEquals(5.0, items[1].grams, 0.0)
        assertEquals(30.0, items[2].grams, 0.0)
        assertTrue(CofidRepository.score("coffee, infusion, average", "one coffee", listOf("coffee")) > 0)
    }

    @Test
    fun parsesHouseholdMeasures() {
        val items = MealParser.parse("a splash of milk and a teaspoon of sugar")
        assertEquals("milk", items[0].query)
        assertEquals(30.0, items[0].grams, 0.0)
        assertEquals("sugar", items[1].query)
        assertEquals(5.0, items[1].grams, 0.0)
    }

    @Test
    fun ranksExactCofidNamesHighest() {
        val exact = CofidRepository.score("bananas, flesh only", "bananas, flesh only", listOf("bananas,", "flesh", "only"))
        val partial = CofidRepository.score("bananas, flesh only", "banana", listOf("banana"))
        assertTrue(exact > partial)
        assertTrue(partial > 0)
    }

    @Test
    fun parsesVisionJsonItems() {
        val items = VisionClient(
            geminiKey = "",
            openAiKey = "",
            xaiKey = "",
            openRouterKey = "",
        ).parseItems("""{"items":[{"name":"porridge","grams":150},{"name":"banana","grams":120}]}""")
        assertEquals(2, items.size)
        assertEquals("porridge", items[0].query)
        assertEquals(150.0, items[0].grams, 0.0)
    }

    @Test
    fun detectsConfiguredAiKeys() {
        assertTrue(VisionClient(geminiKey = "", openAiKey = "", xaiKey = "xai-test", openRouterKey = "").hasKey())
        assertTrue(VisionClient(geminiKey = "", openAiKey = "", xaiKey = "", openRouterKey = "or-test").hasKey())
    }
}
