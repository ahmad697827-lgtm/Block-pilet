package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "analysis_history")
data class AnalysisHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestampMs: Long,
    val platform: String,
    val headline: String,
    val summary: String,
    val prompt: String,
    val modelId: String,
    val issueCount: Int,
    val hasHighSeverityIssue: Boolean,
    val rawJson: String,
    val thumbnailPath: String?,
)

@Dao
interface AnalysisHistoryDao {
    @Query("SELECT * FROM analysis_history ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<AnalysisHistoryEntity>>

    @Query("SELECT * FROM analysis_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AnalysisHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AnalysisHistoryEntity): Long

    @Query("DELETE FROM analysis_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM analysis_history")
    suspend fun clearAll()
}

@Database(
    entities = [AnalysisHistoryEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class BlockPilotDatabase : RoomDatabase() {
    abstract fun analysisHistoryDao(): AnalysisHistoryDao

    companion object {
        @Volatile
        private var instance: BlockPilotDatabase? = null

        fun getInstance(context: Context): BlockPilotDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BlockPilotDatabase::class.java,
                    "blockpilot_history.db",
                ).build().also { instance = it }
            }
        }
    }
}
