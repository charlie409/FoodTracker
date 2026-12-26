package com.charlie409.foodtracker

import android.app.Application
import com.charlie409.foodtracker.ai.ApiKeyStore
import com.charlie409.foodtracker.ai.OnDeviceAi
import com.charlie409.foodtracker.ai.VisionClient
import com.charlie409.foodtracker.data.CofidRepository
import com.charlie409.foodtracker.data.FoodSearchService
import com.charlie409.foodtracker.data.OpenFoodFactsClient
import com.charlie409.foodtracker.data.RecentStore
import com.charlie409.foodtracker.health.HealthConnectWriter

class FoodTrackerApp : Application() {
    lateinit var cofid: CofidRepository
        private set
    lateinit var search: FoodSearchService
        private set
    lateinit var recents: RecentStore
        private set
    lateinit var health: HealthConnectWriter
        private set
    lateinit var keys: ApiKeyStore
        private set
    lateinit var onDeviceAi: OnDeviceAi
        private set

    override fun onCreate() {
        super.onCreate()
        cofid = CofidRepository(this)
        search = FoodSearchService(cofid, OpenFoodFactsClient())
        recents = RecentStore(this)
        health = HealthConnectWriter(this)
        keys = ApiKeyStore(this)
        onDeviceAi = OnDeviceAi()
    }

    fun vision(): VisionClient = VisionClient(
        extraGeminiKey = keys.gemini(),
        extraOpenAiKey = keys.openAi(),
        extraXaiKey = keys.xai(),
        extraOpenRouterKey = keys.openRouter(),
        openRouterModel = keys.openRouterModel().ifBlank { BuildConfig.OPENROUTER_MODEL },
        preferredProvider = keys.preferredProvider(),
        onDevice = onDeviceAi,
    )
}
