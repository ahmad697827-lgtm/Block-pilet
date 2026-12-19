package com.example.capture

import android.graphics.Bitmap
import com.example.data.model.AnalysisUiState
import com.example.data.model.BlockAnalysisResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class CaptureStatus {
    IDLE,
    SHARING,
    PAUSED,
}

enum class FrameSource {
    NONE,
    SCREEN_SHARE,
    PICKED_IMAGE,
}

data class CaptureUiSnapshot(
    val status: CaptureStatus = CaptureStatus.IDLE,
    val frameSource: FrameSource = FrameSource.NONE,
    val latestFrame: Bitmap? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val frameCount: Int = 0,
    val lastCapturedAtMs: Long = 0L,
    val lastFrameHash: Long? = null,
    val lastNotificationTip: String? = null,
    val autoAnalyzedCount: Int = 0,
    val lastError: String? = null,
)

/**
 * Shared in-process state bridge between ScreenCaptureService,
 * AnalysisCoordinator, and Jetpack Compose UI.
 */
object ScreenCaptureStateHolder {

    private val _captureState = MutableStateFlow(CaptureUiSnapshot())
    val captureState: StateFlow<CaptureUiSnapshot> = _captureState.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    fun setSharingStarted() {
        _captureState.update {
            it.copy(
                status = CaptureStatus.SHARING,
                lastError = null,
            )
        }
    }

    fun setPaused(paused: Boolean) {
        _captureState.update { current ->
            if (current.status == CaptureStatus.IDLE) current
            else current.copy(status = if (paused) CaptureStatus.PAUSED else CaptureStatus.SHARING)
        }
    }

    fun setStopped(errorMessage: String? = null) {
        _captureState.update {
            it.copy(
                status = CaptureStatus.IDLE,
                lastError = errorMessage,
            )
        }
    }

    fun updateCapturedFrame(bitmap: Bitmap, hash: Long, source: FrameSource = FrameSource.SCREEN_SHARE) {
        _captureState.update {
            it.copy(
                frameSource = source,
                latestFrame = bitmap,
                frameWidth = bitmap.width,
                frameHeight = bitmap.height,
                frameCount = it.frameCount + 1,
                lastCapturedAtMs = System.currentTimeMillis(),
                lastFrameHash = hash,
                lastError = null,
            )
        }
    }

    fun setPickedFrame(bitmap: Bitmap) {
        val hash = FrameDiffHelper.computeDHash(bitmap)
        updateCapturedFrame(bitmap, hash, source = FrameSource.PICKED_IMAGE)
    }

    fun clearPreviewFrame() {
        _captureState.update {
            it.copy(
                latestFrame = null,
                frameSource = FrameSource.NONE,
                frameWidth = 0,
                frameHeight = 0,
                lastFrameHash = null,
            )
        }
    }

    fun clearError() {
        _captureState.update { it.copy(lastError = null) }
    }

    fun incrementAutoAnalyzed() {
        _captureState.update { it.copy(autoAnalyzedCount = it.autoAnalyzedCount + 1) }
    }

    fun updateNotificationTip(tip: String?) {
        _captureState.update { it.copy(lastNotificationTip = tip) }
    }

    fun setAnalysisState(state: AnalysisUiState) {
        _analysisState.value = state
        if (state is AnalysisUiState.Success) {
            val issueTip = state.result.issues.firstOrNull()?.let {
                "Fix: ${it.problem.take(64)}"
            }
            val tip = issueTip ?: state.result.headline
            _captureState.update { it.copy(lastNotificationTip = tip) }
        }
    }

    fun showHistoryResult(
        result: BlockAnalysisResult,
        prompt: String,
        timestampMs: Long,
        modelId: String,
        historyId: Long,
        thumbnail: Bitmap?,
    ) {
        if (thumbnail != null) {
            setPickedFrame(thumbnail)
        }
        _analysisState.value = AnalysisUiState.Success(
            result = result,
            prompt = prompt,
            timestampMs = timestampMs,
            modelId = modelId,
            latencyMs = 0L,
            historyId = historyId,
        )
    }
}
