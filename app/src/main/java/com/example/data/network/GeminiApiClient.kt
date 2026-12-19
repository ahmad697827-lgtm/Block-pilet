package com.example.data.network

import android.graphics.Bitmap
import android.util.Base64
import com.example.data.model.BlockAnalysisResult
import com.example.data.model.BlockPlatform
import com.example.data.model.CaptureQuality
import com.example.data.model.GeminiModel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface GeminiResult<out T> {
    data class Success<T>(val data: T, val rawJson: String, val latencyMs: Long) : GeminiResult<T>
    data class Failure(val message: String, val isAuthError: Boolean = false) : GeminiResult<Nothing>
}

class GeminiApiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val analysisAdapter = moshi.adapter(BlockAnalysisResult::class.java)

    suspend fun testApiKey(
        apiKey: String,
        model: GeminiModel,
    ): GeminiResult<String> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext GeminiResult.Failure("Enter a Gemini API key first.", isAuthError = true)
        }

        val url = "$BASE_URL/models/${model.modelId}"
        val request = Request.Builder()
            .url(url)
            .header(API_KEY_HEADER, trimmedKey)
            .get()
            .build()

        val startMs = System.currentTimeMillis()
        try {
            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - startMs
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val isAuth = response.code == 400 || response.code == 401 || response.code == 403
                    return@withContext GeminiResult.Failure(
                        message = parseErrorMessage(response.code, body),
                        isAuthError = isAuth,
                    )
                }
                val displayName = runCatching {
                    JSONObject(body).optString("displayName").ifBlank { model.displayName }
                }.getOrDefault(model.displayName)
                GeminiResult.Success(data = displayName, rawJson = body, latencyMs = latency)
            }
        } catch (e: IOException) {
            GeminiResult.Failure("Network error: ${e.message ?: "Unable to reach Gemini API."}")
        }
    }

    suspend fun analyzeFrame(
        apiKey: String,
        model: GeminiModel,
        bitmap: Bitmap,
        userPrompt: String,
        platform: BlockPlatform,
        quality: CaptureQuality,
    ): GeminiResult<BlockAnalysisResult> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext GeminiResult.Failure(
                message = "No Gemini API key configured. Add your key in Settings.",
                isAuthError = true,
            )
        }

        val base64Image = encodeBitmapToJpegBase64(bitmap, quality)
        val systemInstruction = buildSystemInstruction(platform)
        val effectivePrompt = userPrompt.trim().ifEmpty {
            "Inspect the visual scripting blocks on this screen. Explain what they do, spot any bugs or missing links, and suggest concrete improvements."
        }

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction)),
                ),
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(JSONObject().put("text", effectivePrompt))
                            .put(
                                JSONObject().put(
                                    "inline_data",
                                    JSONObject()
                                        .put("mime_type", "image/jpeg")
                                        .put("data", base64Image),
                                ),
                            ),
                    ),
                ),
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("temperature", 0.25),
            )
        }

        val url = "$BASE_URL/models/${model.modelId}:generateContent"
        val request = Request.Builder()
            .url(url)
            .header(API_KEY_HEADER, trimmedKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val startMs = System.currentTimeMillis()
        try {
            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - startMs
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val isAuth = response.code == 400 || response.code == 401 || response.code == 403
                    return@withContext GeminiResult.Failure(
                        message = parseErrorMessage(response.code, body),
                        isAuthError = isAuth,
                    )
                }

                val extractedText = extractCandidateText(body)
                    ?: return@withContext GeminiResult.Failure(
                        "Gemini returned an empty response. Try capturing a clearer frame of your blocks.",
                    )

                val cleanedJson = stripCodeFences(extractedText)
                val parsed = parseAnalysisJson(cleanedJson)
                val serialized = analysisAdapter.toJson(parsed)
                GeminiResult.Success(data = parsed, rawJson = serialized, latencyMs = latency)
            }
        } catch (e: IOException) {
            GeminiResult.Failure("Connection error: ${e.message ?: "Check your internet connection."}")
        } catch (e: Exception) {
            GeminiResult.Failure("Failed to parse Gemini response: ${e.message ?: "Unexpected error."}")
        }
    }

    fun parseAnalysisJson(rawJson: String): BlockAnalysisResult {
        return runCatching {
            analysisAdapter.fromJson(stripCodeFences(rawJson))
        }.getOrNull() ?: BlockAnalysisResult(
            detectedPlatform = "Visual Script",
            headline = "Frame Analysis",
            summary = rawJson.trim().take(1800),
        )
    }

    private fun extractCandidateText(responseBody: String): String? {
        return runCatching {
            val root = JSONObject(responseBody)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null
            buildString {
                for (i in 0 until parts.length()) {
                    val text = parts.getJSONObject(i).optString("text")
                    if (text.isNotEmpty()) append(text)
                }
            }.ifBlank { null }
        }.getOrNull()
    }

    private fun stripCodeFences(text: String): String {
        val trimmed = text.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    private fun encodeBitmapToJpegBase64(bitmap: Bitmap, quality: CaptureQuality): String {
        val maxDim = quality.maxDimensionPx
        val scale = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
        } else {
            1f
        }
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }

        val stream = ByteArrayOutputStream()
        target.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, stream)
        if (target !== bitmap) {
            target.recycle()
        }
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private fun parseErrorMessage(code: Int, body: String): String {
        val apiMessage = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")

        return when {
            code == 401 || code == 403 ->
                if (apiMessage.isNotBlank()) "Invalid or restricted API key: $apiMessage"
                else "Invalid or unauthorized Gemini API key. Check your key in Settings."
            code == 429 ->
                "Rate limit or quota reached (HTTP 429). Wait a moment or increase your interval."
            apiMessage.isNotBlank() ->
                "Gemini API error ($code): $apiMessage"
            else ->
                "Gemini API request failed (HTTP $code)."
        }
    }

    private fun buildSystemInstruction(platform: BlockPlatform): String {
        return """
            You are BlockPilot, an expert real-time assistant for visual block-based programming.
            Platform hint: ${platform.hint}.

            Analyze the provided screenshot frame carefully. Focus on any visible coding blocks, nodes, event triggers, loops, conditionals, variables, functions, or error indicators.
            If no coding blocks are visible on screen, state that clearly in `summary` and give one short suggestion to switch to the block editor.

            Return ONLY a valid JSON object matching this exact structure (no markdown fences):
            {
              "detectedPlatform": "Scratch | Blockly | App Inventor | MakeCode | Unreal Blueprints | Other",
              "headline": "Short 3-7 word title describing the script on screen",
              "summary": "Clear 2-3 sentence explanation of what the visible block script accomplishes overall.",
              "blocks": [
                {
                  "name": "Block or stack label verbatim if readable",
                  "category": "Event | Control | Motion | Logic | Variable | Function | Looks | Sound | Other",
                  "explanation": "Concise explanation of what this block does in the script."
                }
              ],
              "issues": [
                {
                  "severity": "High | Medium | Low",
                  "location": "Specific block name or stack",
                  "problem": "What could break or behave unexpectedly",
                  "fix": "Exact block change needed to fix it"
                }
              ],
              "suggestions": ["Up to 4 concise, actionable next steps"],
              "equivalentCode": "Optional clean pseudocode / Python / JS / Kotlin equivalent or empty string if none",
              "codeLanguage": "python | javascript | kotlin | pseudocode"
            }
        """.trimIndent()
    }

    private companion object {
        const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        const val API_KEY_HEADER = "x-goog-api-key"
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
