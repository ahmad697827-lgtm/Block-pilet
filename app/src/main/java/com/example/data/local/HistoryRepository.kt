package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class HistoryRepository(
    context: Context,
    private val dao: AnalysisHistoryDao,
) {
    private val capturesDir = File(context.applicationContext.filesDir, "captures").apply {
        if (!exists()) mkdirs()
    }

    fun observeHistory(): Flow<List<AnalysisHistoryEntity>> = dao.observeAll()

    suspend fun getById(id: Long): AnalysisHistoryEntity? = dao.getById(id)

    suspend fun saveEntry(
        timestampMs: Long,
        platform: String,
        headline: String,
        summary: String,
        prompt: String,
        modelId: String,
        issueCount: Int,
        hasHighSeverityIssue: Boolean,
        rawJson: String,
        thumbnail: Bitmap?,
    ): Long = withContext(Dispatchers.IO) {
        val thumbnailPath = thumbnail?.let { saveThumbnail(it, timestampMs) }
        dao.insert(
            AnalysisHistoryEntity(
                timestampMs = timestampMs,
                platform = platform,
                headline = headline,
                summary = summary,
                prompt = prompt,
                modelId = modelId,
                issueCount = issueCount,
                hasHighSeverityIssue = hasHighSeverityIssue,
                rawJson = rawJson,
                thumbnailPath = thumbnailPath,
            ),
        )
    }

    suspend fun deleteEntry(entity: AnalysisHistoryEntity) = withContext(Dispatchers.IO) {
        entity.thumbnailPath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deleteById(entity.id)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        capturesDir.listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }
        dao.clearAll()
    }

    suspend fun loadThumbnail(path: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext null
        val file = File(path)
        if (!file.exists()) return@withContext null
        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    private fun saveThumbnail(bitmap: Bitmap, timestampMs: Long): String? {
        return runCatching {
            val maxEdge = 640
            val scale = if (bitmap.width > maxEdge || bitmap.height > maxEdge) {
                minOf(maxEdge.toFloat() / bitmap.width, maxEdge.toFloat() / bitmap.height)
            } else {
                1f
            }
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            val file = File(capturesDir, "frame_$timestampMs.jpg")
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
            }
            if (scaled !== bitmap) {
                scaled.recycle()
            }
            file.absolutePath
        }.getOrNull()
    }
}
