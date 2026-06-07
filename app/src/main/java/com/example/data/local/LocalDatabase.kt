package com.example.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "search_history")
data class HistoryItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val questionText: String,
    val recognizedText: String, // OCR analyzed text
    val subject: String,        // e.g. "Mathematics", "Physics"
    val queryUsed: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_explanations")
data class SavedExplanation(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val videoId: String,
    val title: String,
    val channelName: String,
    val duration: String,
    val timestampStr: String,  // e.g. "12:45"
    val summary: String,       // AI section summary
    val videoUrl: String,      // direct youtube link
    val thumbnail: String,     // Video thumbnail url
    val addedAt: Long = System.currentTimeMillis()
)

@Dao
interface HistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<HistoryItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(item: HistoryItem): Long

    @Query("DELETE FROM search_history WHERE id = :id")
    suspend fun deleteHistoryById(id: Int)

    @Query("DELETE FROM search_history")
    suspend fun clearHistory()
}

@Dao
interface SavedExplanationDao {
    @Query("SELECT * FROM saved_explanations ORDER BY addedAt DESC")
    fun getAllBookmarks(): Flow<List<SavedExplanation>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_explanations WHERE videoId = :videoId LIMIT 1)")
    fun isBookmarkedFlow(videoId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_explanations WHERE videoId = :videoId LIMIT 1)")
    suspend fun isBookmarked(videoId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveExplanation(explanation: SavedExplanation)

    @Query("DELETE FROM saved_explanations WHERE videoId = :videoId")
    suspend fun deleteExplanationByVideoId(videoId: String)
}

@Database(entities = [HistoryItem::class, SavedExplanation::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun savedExplanationDao(): SavedExplanationDao
}
