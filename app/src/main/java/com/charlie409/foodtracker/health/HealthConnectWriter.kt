package com.charlie409.foodtracker.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import com.charlie409.foodtracker.data.LoggedPortion
import com.charlie409.foodtracker.data.MealKind
import com.charlie409.foodtracker.data.scale
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class HealthConnectWriter(private val context: Context) {
    val permissions: Set<String> = setOf(
        HealthPermission.getWritePermission(NutritionRecord::class),
        HealthPermission.getWritePermission(HydrationRecord::class),
    )

    fun sdkStatus(): Int = HealthConnectClient.getSdkStatus(context)

    fun clientOrNull(): HealthConnectClient? {
        return if (sdkStatus() == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }
    }

    suspend fun granted(): Boolean {
        val client = clientOrNull() ?: return false
        return client.permissionController.getGrantedPermissions().containsAll(permissions)
    }

    suspend fun write(portions: List<LoggedPortion>): WriteResult {
        val client = clientOrNull()
            ?: return WriteResult.Unavailable("Health Connect is not available on this device.")
        if (!granted()) {
            return WriteResult.NeedsPermission
        }
        val now = Instant.now()
        val offset = ZoneId.systemDefault().rules.getOffset(now)
        val records = mutableListOf<androidx.health.connect.client.records.Record>()
        portions.forEach { portion ->
            val scaled = portion.food.per100g.scale(portion.grams)
            val end = now.plusSeconds(60)
            records += NutritionRecord(
                startTime = now,
                startZoneOffset = offset,
                endTime = end,
                endZoneOffset = offset,
                metadata = Metadata.manualEntry(
                    clientRecordId = UUID.randomUUID().toString(),
                ),
                energy = scaled.kcal?.let { Energy.kilocalories(it) },
                protein = scaled.proteinG.mass(),
                totalFat = scaled.fatG.mass(),
                totalCarbohydrate = scaled.carbG.mass(),
                sugar = scaled.sugarsG.mass(),
                dietaryFiber = scaled.fibreG.mass(),
                saturatedFat = scaled.satFatG.mass(),
                monounsaturatedFat = scaled.monoFatG.mass(),
                polyunsaturatedFat = scaled.polyFatG.mass(),
                transFat = scaled.transFatG.mass(),
                cholesterol = scaled.cholesterolG.mass(),
                sodium = scaled.sodiumG.mass(),
                potassium = scaled.potassiumG.mass(),
                calcium = scaled.calciumG.mass(),
                magnesium = scaled.magnesiumG.mass(),
                phosphorus = scaled.phosphorusG.mass(),
                iron = scaled.ironG.mass(),
                copper = scaled.copperG.mass(),
                zinc = scaled.zincG.mass(),
                chloride = scaled.chlorideG.mass(),
                manganese = scaled.manganeseG.mass(),
                selenium = scaled.seleniumG.mass(),
                iodine = scaled.iodineG.mass(),
                vitaminA = scaled.vitaminAG.mass(),
                vitaminD = scaled.vitaminDG.mass(),
                vitaminE = scaled.vitaminEG.mass(),
                vitaminK = scaled.vitaminKG.mass(),
                thiamin = scaled.thiaminG.mass(),
                riboflavin = scaled.riboflavinG.mass(),
                niacin = scaled.niacinG.mass(),
                vitaminB6 = scaled.vitaminB6G.mass(),
                vitaminB12 = scaled.vitaminB12G.mass(),
                folate = scaled.folateG.mass(),
                pantothenicAcid = scaled.pantothenicG.mass(),
                biotin = scaled.biotinG.mass(),
                vitaminC = scaled.vitaminCG.mass(),
                caffeine = scaled.caffeineG.mass(),
                name = portion.food.name,
                mealType = portion.mealType.toHealthMeal(),
            )
            if (portion.food.isDrink) {
                records += HydrationRecord(
                    startTime = now,
                    startZoneOffset = offset,
                    endTime = end,
                    endZoneOffset = offset,
                    volume = Volume.milliliters(portion.grams),
                    metadata = Metadata.manualEntry(
                        clientRecordId = UUID.randomUUID().toString(),
                    ),
                )
            }
        }
        client.insertRecords(records)
        return WriteResult.Ok(records.size)
    }

    private fun Double?.mass(): Mass? = this?.takeIf { it >= 0.0 }?.let { Mass.grams(it) }

    private fun MealKind.toHealthMeal(): Int = when (this) {
        MealKind.BREAKFAST -> MealType.MEAL_TYPE_BREAKFAST
        MealKind.LUNCH -> MealType.MEAL_TYPE_LUNCH
        MealKind.DINNER -> MealType.MEAL_TYPE_DINNER
        MealKind.SNACK -> MealType.MEAL_TYPE_SNACK
    }
}

sealed class WriteResult {
    data class Ok(val records: Int) : WriteResult()
    data object NeedsPermission : WriteResult()
    data class Unavailable(val reason: String) : WriteResult()
    data class Failed(val reason: String) : WriteResult()
}
