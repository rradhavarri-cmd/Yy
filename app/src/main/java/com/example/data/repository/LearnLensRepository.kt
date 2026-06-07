package com.example.data.repository

import android.graphics.Bitmap
import com.example.data.local.HistoryDao
import com.example.data.local.HistoryItem
import com.example.data.local.SavedExplanation
import com.example.data.local.SavedExplanationDao
import com.example.data.network.LearnLensNetwork
import com.example.data.network.VideoDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class LearnLensRepository(
    private val historyDao: HistoryDao,
    private val savedExplanationDao: SavedExplanationDao
) {
    val searchHistory: Flow<List<HistoryItem>> = historyDao.getAllHistory()
    val bookmarks: Flow<List<SavedExplanation>> = savedExplanationDao.getAllBookmarks()

    fun isBookmarked(videoId: String): Flow<Boolean> = savedExplanationDao.isBookmarkedFlow(videoId)

    suspend fun addBookmark(video: VideoDetails) = withContext(Dispatchers.IO) {
        val fav = SavedExplanation(
            videoId = video.videoId,
            title = video.title,
            channelName = video.channelName,
            duration = video.duration,
            timestampStr = video.timestampStr,
            summary = video.summary,
            videoUrl = video.videoUrl,
            thumbnail = video.thumbnailUrl
        )
        savedExplanationDao.saveExplanation(fav)
    }

    suspend fun removeBookmark(videoId: String) = withContext(Dispatchers.IO) {
        savedExplanationDao.deleteExplanationByVideoId(videoId)
    }

    suspend fun deleteHistoryItem(id: Int) = withContext(Dispatchers.IO) {
        historyDao.deleteHistoryById(id)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        historyDao.clearHistory()
    }

    /**
     * Executes the educational solver pipeline.
     */
    suspend fun processAndSolveQuestion(
        bitmap: Bitmap?,
        textFallback: String?
    ): SolveResult = withContext(Dispatchers.IO) {
        try {
            // Step 1: Detect subject and perform OCR/cleaning with Gemini
            val analysis = LearnLensNetwork.analyzeQuestion(bitmap, textFallback)

            // Step 2: Search YouTube using the optimized educational query
            val candidates = LearnLensNetwork.searchYouTubeVideos(analysis.optimizedQuery)

            // Step 3: Run AI Relevance ranking on titles + descriptions for timestamps/summaries
            val rankedVideos = LearnLensNetwork.analyzeAndRankVideos(
                question = analysis.originalText,
                subject = analysis.subject,
                candidates = candidates
            )

            // Step 4: Add to local Search History Database as scanned event
            val historyId = historyDao.insertHistory(
                HistoryItem(
                    questionText = textFallback ?: "Photo Scanned Question Idea",
                    recognizedText = analysis.originalText,
                    subject = analysis.subject,
                    queryUsed = analysis.optimizedQuery
                )
            ).toInt()

            SolveResult.Success(
                historyId = historyId,
                originalText = analysis.originalText,
                subject = analysis.subject,
                queryUsed = analysis.optimizedQuery,
                videos = rankedVideos
            )
        } catch (e: Exception) {
            SolveResult.Failure(e.localizedMessage ?: "Unknown pipeline resolution failure")
        }
    }
}

sealed interface SolveResult {
    data class Success(
        val historyId: Int,
        val originalText: String,
        val subject: String,
        val queryUsed: String,
        val videos: List<VideoDetails>
    ) : SolveResult

    data class Failure(val errorMsg: String) : SolveResult
}
