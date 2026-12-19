package com.example.data.model

import com.example.ui.theme.ThemeMode
import com.squareup.moshi.JsonClass

enum class GeminiModel(
    val modelId: String,
    val displayName: String,
    val subtitle: String,
) {
    GEMINI_3_5_FLASH(
        modelId = "gemini-3.5-flash",
        displayName = "Gemini 3.5 Flash",
        subtitle = "Newest fast model",
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash Lite",
        subtitle = "Lightest and cheapest",
    ),
    GEMINI_2_5_FLASH(
        modelId = "gemini-2.5-flash",
        displayName = "Gemini 2.5 Flash",
        subtitle = "Fast multimodal reasoning (Recommended)",
    ),
    GEMINI_2_5_PRO(
        modelId = "gemini-2.5-pro",
        displayName = "Gemini 2.5 Pro",
        subtitle = "Deep logic debugging for large block trees",
    ),
    GEMINI_2_0_FLASH(
        modelId = "gemini-2.0-flash",
        displayName = "Gemini 2.0 Flash",
        subtitle = "Ultra-low latency frame inspection",
    );

    companion object {
        fun fromId(id: String?): GeminiModel =
            entries.firstOrNull { it.modelId == id } ?: GEMINI_2_5_FLASH
    }
}

enum class BlockPlatform(val label: String, val hint: String) {
    AUTO("Auto-detect", "Auto-detect any visual block scripting environment"),
    SCRATCH("Scratch", "Scratch 3.0 / TurboWarp blocks"),
    BLOCKLY("Blockly", "Google Blockly / web block editors"),
    APP_INVENTOR("App Inventor", "MIT App Inventor / Kodular / Thunkable blocks"),
    MAKECODE("MakeCode", "Microsoft MakeCode (Minecraft / micro:bit)"),
    BLUEPRINTS("Blueprints", "Unreal Engine Blueprint visual scripting");

    companion object {
        fun fromName(name: String?): BlockPlatform =
            entries.firstOrNull { it.name == name } ?: AUTO
    }
}

enum class CaptureQuality(val label: String, val maxDimensionPx: Int, val jpegQuality: Int) {
    STANDARD_720P("Standard (1280px)", 1280, 78),
    SHARP_1080P("Sharp (1920px)", 1920, 86);

    companion object {
        fun fromName(name: String?): CaptureQuality =
            entries.firstOrNull { it.name == name } ?: STANDARD_720P
    }
}

data class AppSettings(
    val hasApiKey: Boolean = false,
    val maskedApiKey: String? = null,
    val isUsingBuiltInKey: Boolean = false,
    val selectedModel: GeminiModel = GeminiModel.GEMINI_2_5_FLASH,
    val blockPlatform: BlockPlatform = BlockPlatform.AUTO,
    val captureIntervalSeconds: Int = 5,
    val captureQuality: CaptureQuality = CaptureQuality.STANDARD_720P,
    val skipUnchangedFrames: Boolean = true,
    val saveHistory: Boolean = true,
    val autoAnalyzeEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
)

@JsonClass(generateAdapter = true)
data class BlockAnalysisResult(
    val detectedPlatform: String = "Unknown",
    val headline: String = "Block Analysis",
    val summary: String = "",
    val blocks: List<BlockBreakdown> = emptyList(),
    val issues: List<BlockIssue> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val equivalentCode: String? = null,
    val codeLanguage: String? = null,
)

@JsonClass(generateAdapter = true)
data class BlockBreakdown(
    val name: String = "",
    val category: String = "Other",
    val explanation: String = "",
)

@JsonClass(generateAdapter = true)
data class BlockIssue(
    val severity: String = "Medium",
    val location: String = "",
    val problem: String = "",
    val fix: String = "",
)

sealed interface AnalysisUiState {
    data object Idle : AnalysisUiState
    data class Loading(val prompt: String) : AnalysisUiState
    data class Success(
        val result: BlockAnalysisResult,
        val prompt: String,
        val timestampMs: Long,
        val modelId: String,
        val latencyMs: Long,
        val historyId: Long? = null,
    ) : AnalysisUiState

    data class Error(
        val message: String,
        val isAuthError: Boolean = false,
    ) : AnalysisUiState
}

sealed interface KeyTestState {
    data object Idle : KeyTestState
    data object Testing : KeyTestState
    data class Success(val latencyMs: Long, val modelName: String) : KeyTestState
    data class Failure(val message: String) : KeyTestState
}
