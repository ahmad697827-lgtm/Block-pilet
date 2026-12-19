package com.example.capture

import android.graphics.Bitmap
import com.example.data.local.HistoryRepository
import com.example.data.model.AnalysisUiState
import com.example.data.network.GeminiApiClient
import com.example.data.network.GeminiResult
import com.example.data.preferences.SettingsRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates Gemini Vision frame analysis across both the Compose UI and
 * ScreenCaptureService notification actions / auto-analyze loop.
 */
class FrameAnalysisCoordinator(
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository,
    private val geminiApiClient: GeminiApiClient,
) {
    private val analysisMutex = Mutex()
    private var lastAnalyzedHash: Long? = null

    suspend fun analyzeCurrentFrame(
        prompt: String,
        explicitBitmap: Bitmap? = null,
        isAutoTrigger: Boolean = false,
        onStatusUpdated: ((String) -> Unit)? = null,
    ): Boolean {
        if (!analysisMutex.tryLock()) {
            return false
        }
        try {
            val settings = settingsRepository.settings.value
            val apiKey = settingsRepository.getApiKey()
            if (apiKey.isNullOrBlank()) {
                val message = "Add your Gemini API key in Settings before analyzing frames."
                ScreenCaptureStateHolder.setAnalysisState(
                    AnalysisUiState.Error(message = message, isAuthError = true),
                )
                onStatusUpdated?.invoke(message)
                return false
            }

            val snapshot = ScreenCaptureStateHolder.captureState.value
            val bitmap = explicitBitmap ?: snapshot.latestFrame
            if (bitmap == null) {
                val message = "No captured frame yet. Start screen share or pick a screenshot."
                if (!isAutoTrigger) {
                    ScreenCaptureStateHolder.setAnalysisState(AnalysisUiState.Error(message))
                }
                onStatusUpdated?.invoke(message)
                return false
            }

            val frameHash = FrameDiffHelper.computeDHash(bitmap)
            if (isAutoTrigger && settings.skipUnchangedFrames &&
                !FrameDiffHelper.isSignificantlyDifferent(lastAnalyzedHash, frameHash)
            ) {
                return false
            }

            val effectivePrompt = prompt.trim().ifEmpty {
                "Inspect the visual scripting blocks on screen. Explain what they do, spot any bugs, and suggest improvements."
            }

            ScreenCaptureStateHolder.setAnalysisState(AnalysisUiState.Loading(effectivePrompt))
            onStatusUpdated?.invoke("Gemini is inspecting blocks on screen…")

            return when (
                val result = geminiApiClient.analyzeFrame(
                    apiKey = apiKey,
                    model = settings.selectedModel,
                    bitmap = bitmap,
                    userPrompt = effectivePrompt,
                    platform = settings.blockPlatform,
                    quality = settings.captureQuality,
                )
            ) {
                is GeminiResult.Success -> {
                    lastAnalyzedHash = frameHash
                    if (isAutoTrigger) {
                        ScreenCaptureStateHolder.incrementAutoAnalyzed()
                    }
                    val now = System.currentTimeMillis()
                    val hasHigh = result.data.issues.any { it.severity.equals("High", ignoreCase = true) }
                    val savedId = if (settings.saveHistory) {
                        historyRepository.saveEntry(
                            timestampMs = now,
                            platform = result.data.detectedPlatform,
                            headline = result.data.headline,
                            summary = result.data.summary,
                            prompt = effectivePrompt,
                            modelId = settings.selectedModel.modelId,
                            issueCount = result.data.issues.size,
                            hasHighSeverityIssue = hasHigh,
                            rawJson = result.rawJson,
                            thumbnail = bitmap,
                        )
                    } else {
                        null
                    }

                    ScreenCaptureStateHolder.setAnalysisState(
                        AnalysisUiState.Success(
                            result = result.data,
                            prompt = effectivePrompt,
                            timestampMs = now,
                            modelId = settings.selectedModel.modelId,
                            latencyMs = result.latencyMs,
                            historyId = savedId,
                        ),
                    )
                    val tip = result.data.issues.firstOrNull()?.let {
                        "${result.data.headline} — Fix: ${it.problem}"
                    } ?: result.data.headline
                    onStatusUpdated?.invoke(tip)
                    true
                }

                is GeminiResult.Failure -> {
                    ScreenCaptureStateHolder.setAnalysisState(
                        AnalysisUiState.Error(
                            message = result.message,
                            isAuthError = result.isAuthError,
                        ),
                    )
                    onStatusUpdated?.invoke(result.message)
                    false
                }
            }
        } finally {
            analysisMutex.unlock()
        }
    }

    fun resetDeduplicationHash() {
        lastAnalyzedHash = null
    }
}
