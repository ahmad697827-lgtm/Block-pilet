package com.example.data.preferences

import android.content.Context
import com.example.BuildConfig
import com.example.data.model.AppSettings
import com.example.data.model.BlockPlatform
import com.example.data.model.CaptureQuality
import com.example.data.model.GeminiModel
import com.example.data.security.ApiKeyVault
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class SettingsRepository(
    context: Context,
    val apiKeyVault: ApiKeyVault,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun loadSettings(): AppSettings {
        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name)
        val themeMode = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.DARK
        val hasCustomKey = apiKeyVault.hasApiKey()
        val builtInKey = getBuiltInApiKey()
        val usingBuiltIn = !hasCustomKey && builtInKey != null
        return AppSettings(
            hasApiKey = hasCustomKey || builtInKey != null,
            maskedApiKey = if (hasCustomKey) {
                apiKeyVault.getMaskedFingerprint()
            } else {
                builtInKey?.let(::buildFingerprint)
            },
            isUsingBuiltInKey = usingBuiltIn,
            selectedModel = GeminiModel.fromId(prefs.getString(KEY_MODEL_ID, null)),
            blockPlatform = BlockPlatform.fromName(prefs.getString(KEY_BLOCK_PLATFORM, null)),
            captureIntervalSeconds = prefs.getInt(KEY_INTERVAL_SECONDS, 5).coerceIn(2, 15),
            captureQuality = CaptureQuality.fromName(prefs.getString(KEY_CAPTURE_QUALITY, null)),
            skipUnchangedFrames = prefs.getBoolean(KEY_SKIP_UNCHANGED, true),
            saveHistory = prefs.getBoolean(KEY_SAVE_HISTORY, true),
            autoAnalyzeEnabled = prefs.getBoolean(KEY_AUTO_ANALYZE, false),
            themeMode = themeMode,
        )
    }

    fun saveApiKey(rawKey: String): Boolean {
        val saved = apiKeyVault.saveApiKey(rawKey)
        if (saved) {
            _settings.update {
                it.copy(
                    hasApiKey = true,
                    maskedApiKey = apiKeyVault.getMaskedFingerprint(),
                    isUsingBuiltInKey = false,
                )
            }
        }
        return saved
    }

    fun removeApiKey() {
        apiKeyVault.clearApiKey()
        val builtInKey = getBuiltInApiKey()
        _settings.update {
            it.copy(
                hasApiKey = builtInKey != null,
                maskedApiKey = builtInKey?.let(::buildFingerprint),
                isUsingBuiltInKey = builtInKey != null,
            )
        }
    }

    fun getApiKey(): String? {
        return apiKeyVault.getApiKey()?.takeIf { it.isNotBlank() } ?: getBuiltInApiKey()
    }

    private fun getBuiltInApiKey(): String? {
        val candidate = BuildConfig.GEMINI_API_KEY.trim()
        if (candidate.isEmpty() ||
            candidate == "MY_GEMINI_API_KEY" ||
            candidate == "MY_GEMINI_API_KEY_DEFAULT_VALUE"
        ) {
            return null
        }
        return candidate
    }

    private fun buildFingerprint(key: String): String {
        return if (key.length <= 8) {
            "••••${key.takeLast(2)}"
        } else {
            "${key.take(4)}••••••••${key.takeLast(4)}"
        }
    }

    fun setModel(model: GeminiModel) {
        prefs.edit().putString(KEY_MODEL_ID, model.modelId).apply()
        _settings.update { it.copy(selectedModel = model) }
    }

    fun setBlockPlatform(platform: BlockPlatform) {
        prefs.edit().putString(KEY_BLOCK_PLATFORM, platform.name).apply()
        _settings.update { it.copy(blockPlatform = platform) }
    }

    fun setCaptureInterval(seconds: Int) {
        val clamped = seconds.coerceIn(2, 15)
        prefs.edit().putInt(KEY_INTERVAL_SECONDS, clamped).apply()
        _settings.update { it.copy(captureIntervalSeconds = clamped) }
    }

    fun setCaptureQuality(quality: CaptureQuality) {
        prefs.edit().putString(KEY_CAPTURE_QUALITY, quality.name).apply()
        _settings.update { it.copy(captureQuality = quality) }
    }

    fun setSkipUnchangedFrames(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SKIP_UNCHANGED, enabled).apply()
        _settings.update { it.copy(skipUnchangedFrames = enabled) }
    }

    fun setSaveHistory(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SAVE_HISTORY, enabled).apply()
        _settings.update { it.copy(saveHistory = enabled) }
    }

    fun setAutoAnalyze(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_ANALYZE, enabled).apply()
        _settings.update { it.copy(autoAnalyzeEnabled = enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _settings.update { it.copy(themeMode = mode) }
    }

    private companion object {
        const val PREFS_NAME = "blockpilot_settings"
        const val KEY_MODEL_ID = "selected_model_id"
        const val KEY_BLOCK_PLATFORM = "block_platform"
        const val KEY_INTERVAL_SECONDS = "capture_interval_seconds"
        const val KEY_CAPTURE_QUALITY = "capture_quality"
        const val KEY_SKIP_UNCHANGED = "skip_unchanged_frames"
        const val KEY_SAVE_HISTORY = "save_history"
        const val KEY_AUTO_ANALYZE = "auto_analyze"
        const val KEY_THEME_MODE = "theme_mode"
    }
}
