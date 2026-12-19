package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.capture.CaptureUiSnapshot
import com.example.capture.ScreenCaptureService
import com.example.capture.ScreenCaptureStateHolder
import com.example.data.local.AnalysisHistoryEntity
import com.example.data.model.AnalysisUiState
import com.example.data.model.AppSettings
import com.example.data.model.BlockAnalysisResult
import com.example.data.model.BlockPlatform
import com.example.data.model.CaptureQuality
import com.example.data.model.GeminiModel
import com.example.data.model.KeyTestState
import com.example.data.network.GeminiResult
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class HistoryFilter(val label: String) {
    ALL("All"),
    BUGS("Bugs Found"),
    CLEAN("Clean"),
}

class BlockPilotViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings

    val captureState: StateFlow<CaptureUiSnapshot> = ScreenCaptureStateHolder.captureState
    val analysisState: StateFlow<AnalysisUiState> = ScreenCaptureStateHolder.analysisState

    val historyEntries: StateFlow<List<AnalysisHistoryEntity>> = container.historyRepository
        .observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _promptText = MutableStateFlow("")
    val promptText: StateFlow<String> = _promptText.asStateFlow()

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    private val _keyTestState = MutableStateFlow<KeyTestState>(KeyTestState.Idle)
    val keyTestState: StateFlow<KeyTestState> = _keyTestState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _selectedHistoryId = MutableStateFlow<Long?>(null)
    val selectedHistoryId: StateFlow<Long?> = _selectedHistoryId.asStateFlow()

    fun updatePrompt(value: String) {
        _promptText.value = value
    }

    fun applyQuickPrompt(prompt: String, autoSend: Boolean = false) {
        _promptText.value = prompt
        if (autoSend && captureState.value.latestFrame != null) {
            analyzeCurrentFrame(prompt)
        }
    }

    fun analyzeCurrentFrame(customPrompt: String? = null) {
        val promptToUse = (customPrompt ?: _promptText.value).trim()
        viewModelScope.launch {
            container.coordinator.analyzeCurrentFrame(prompt = promptToUse)
        }
    }

    fun onMediaProjectionResult(context: Context, resultCode: Int, data: Intent?) {
        if (data == null) {
            ScreenCaptureStateHolder.setStopped("Screen capture permission was canceled.")
            return
        }
        val startIntent = ScreenCaptureService.createStartIntent(context, resultCode, data)
        ContextCompat.startForegroundService(context, startIntent)
    }

    fun togglePauseCapture(context: Context) {
        context.startService(
            ScreenCaptureService.createActionIntent(context, ScreenCaptureService.ACTION_PAUSE_TOGGLE),
        )
    }

    fun stopCapture(context: Context) {
        context.startService(
            ScreenCaptureService.createActionIntent(context, ScreenCaptureService.ACTION_STOP),
        )
    }

    fun clearPreviewFrame() {
        ScreenCaptureStateHolder.clearPreviewFrame()
        ScreenCaptureStateHolder.setAnalysisState(AnalysisUiState.Idle)
    }

    fun dismissCaptureError() {
        ScreenCaptureStateHolder.clearError()
    }

    fun loadPickedScreenshot(uri: Uri) {
        viewModelScope.launch {
            val bitmap = decodeBitmapFromUri(uri)
            if (bitmap == null) {
                _snackbarEvents.tryEmit("Unable to load selected image.")
                return@launch
            }
            ScreenCaptureStateHolder.setPickedFrame(bitmap)
            container.coordinator.resetDeduplicationHash()
            if (settings.value.hasApiKey) {
                container.coordinator.analyzeCurrentFrame(prompt = _promptText.value)
            } else {
                _snackbarEvents.tryEmit("Screenshot loaded. Add your Gemini API key in Settings to analyze.")
            }
        }
    }

    private suspend fun decodeBitmapFromUri(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = getApplication<Application>().contentResolver
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(resolver, uri)
            }
            val maxEdge = settings.value.captureQuality.maxDimensionPx
            if (raw.width > maxEdge || raw.height > maxEdge) {
                val scale = minOf(maxEdge.toFloat() / raw.width, maxEdge.toFloat() / raw.height)
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } else {
                raw
            }
        }.getOrNull()
    }

    // Settings & API Key Actions
    fun saveApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            _snackbarEvents.tryEmit("Enter a Gemini API key first.")
            return
        }
        val saved = container.settingsRepository.saveApiKey(trimmed)
        if (saved) {
            _keyTestState.value = KeyTestState.Idle
            _snackbarEvents.tryEmit("API key encrypted and saved on device.")
        } else {
            _snackbarEvents.tryEmit("Could not encrypt API key on this device.")
        }
    }

    fun removeApiKey() {
        container.settingsRepository.removeApiKey()
        _keyTestState.value = KeyTestState.Idle
        _snackbarEvents.tryEmit("API key removed from device.")
    }

    fun testApiKey(candidateKey: String?) {
        val keyToTest = candidateKey?.trim().takeIf { !it.isNullOrEmpty() }
            ?: container.settingsRepository.getApiKey()
        if (keyToTest.isNullOrBlank()) {
            _keyTestState.value = KeyTestState.Failure("Enter or save a Gemini API key first.")
            return
        }
        viewModelScope.launch {
            _keyTestState.value = KeyTestState.Testing
            val model = settings.value.selectedModel
            when (val result = container.geminiApiClient.testApiKey(keyToTest, model)) {
                is GeminiResult.Success -> {
                    _keyTestState.value = KeyTestState.Success(
                        latencyMs = result.latencyMs,
                        modelName = result.data,
                    )
                }
                is GeminiResult.Failure -> {
                    _keyTestState.value = KeyTestState.Failure(result.message)
                }
            }
        }
    }

    fun resetKeyTestState() {
        _keyTestState.value = KeyTestState.Idle
    }

    fun setModel(model: GeminiModel) {
        container.settingsRepository.setModel(model)
        _keyTestState.value = KeyTestState.Idle
    }

    fun setBlockPlatform(platform: BlockPlatform) {
        container.settingsRepository.setBlockPlatform(platform)
    }

    fun setCaptureInterval(seconds: Int) {
        container.settingsRepository.setCaptureInterval(seconds)
    }

    fun setCaptureQuality(quality: CaptureQuality) {
        container.settingsRepository.setCaptureQuality(quality)
    }

    fun setSkipUnchangedFrames(enabled: Boolean) {
        container.settingsRepository.setSkipUnchangedFrames(enabled)
    }

    fun setSaveHistory(enabled: Boolean) {
        container.settingsRepository.setSaveHistory(enabled)
    }

    fun setAutoAnalyze(enabled: Boolean) {
        container.settingsRepository.setAutoAnalyze(enabled)
    }

    fun setThemeMode(mode: ThemeMode) {
        container.settingsRepository.setThemeMode(mode)
    }

    // History Actions
    fun updateHistorySearch(query: String) {
        _historySearchQuery.value = query
    }

    fun updateHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun selectHistoryEntry(id: Long?) {
        _selectedHistoryId.value = id
    }

    fun parseHistoryResult(rawJson: String): BlockAnalysisResult {
        return container.geminiApiClient.parseAnalysisJson(rawJson)
    }

    suspend fun loadHistoryThumbnail(path: String?): Bitmap? {
        return container.historyRepository.loadThumbnail(path)
    }

    fun inspectHistoryInLive(entry: AnalysisHistoryEntity, onNavigateLive: () -> Unit) {
        viewModelScope.launch {
            val thumbnail = container.historyRepository.loadThumbnail(entry.thumbnailPath)
            val parsed = container.geminiApiClient.parseAnalysisJson(entry.rawJson)
            ScreenCaptureStateHolder.showHistoryResult(
                result = parsed,
                prompt = entry.prompt,
                timestampMs = entry.timestampMs,
                modelId = entry.modelId,
                historyId = entry.id,
                thumbnail = thumbnail,
            )
            _promptText.value = ""
            onNavigateLive()
        }
    }

    fun deleteHistoryEntry(entry: AnalysisHistoryEntity) {
        viewModelScope.launch {
            if (_selectedHistoryId.value == entry.id) {
                _selectedHistoryId.value = null
            }
            container.historyRepository.deleteEntry(entry)
            _snackbarEvents.tryEmit("Analysis deleted.")
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            _selectedHistoryId.value = null
            container.historyRepository.clearAll()
            _snackbarEvents.tryEmit("History cleared.")
        }
    }

    fun showToast(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BlockPilotViewModel(application, container) as T
        }
    }
}
