package com.example

import android.app.Application
import com.example.capture.FrameAnalysisCoordinator
import com.example.data.local.BlockPilotDatabase
import com.example.data.local.HistoryRepository
import com.example.data.network.GeminiApiClient
import com.example.data.preferences.SettingsRepository
import com.example.data.security.ApiKeyVault

class AppContainer(application: Application) {
    val apiKeyVault = ApiKeyVault(application)
    val settingsRepository = SettingsRepository(application, apiKeyVault)
    private val database = BlockPilotDatabase.getInstance(application)
    val historyRepository = HistoryRepository(application, database.analysisHistoryDao())
    val geminiApiClient = GeminiApiClient()
    val coordinator = FrameAnalysisCoordinator(
        settingsRepository = settingsRepository,
        historyRepository = historyRepository,
        geminiApiClient = geminiApiClient,
    )
}

class BlockPilotApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
