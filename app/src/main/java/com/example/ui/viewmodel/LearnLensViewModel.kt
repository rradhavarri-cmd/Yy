package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryItem
import com.example.data.local.SavedExplanation
import com.example.data.network.LearnLensNetwork
import com.example.data.network.VideoDetails
import com.example.data.repository.LearnLensRepository
import com.example.data.repository.SolveResult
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

class LearnLensViewModel(application: Application) : AndroidViewModel(application) {
    private val TAG = "LearnLensViewModel"

    // Local DB & Repo Initiation
    private val database = Room.databaseBuilder(
        application,
        AppDatabase::class.java,
        "learnlens_db"
    ).fallbackToDestructiveMigration().build()

    private val repository = LearnLensRepository(
        historyDao = database.historyDao(),
        savedExplanationDao = database.savedExplanationDao()
    )

    // UI Navigation States
    sealed interface AppScreen {
        object Home : AppScreen
        object CropEnhance : AppScreen
        object Loading : AppScreen
        object Results : AppScreen
        object Bookmarks : AppScreen
        object History : AppScreen
    }

    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.Home)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    // Database Reactive Flows
    val searchHistory: StateFlow<List<HistoryItem>> = repository.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<SavedExplanation>> = repository.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Capture & OCR Image tuning states
    private val _capturedBitmap = MutableStateFlow<Bitmap?>(null)
    val capturedBitmap: StateFlow<Bitmap?> = _capturedBitmap.asStateFlow()

    private val _processedBitmap = MutableStateFlow<Bitmap?>(null)
    val processedBitmap: StateFlow<Bitmap?> = _processedBitmap.asStateFlow()

    // Sliders for visual enhancement
    val contrastValue = MutableStateFlow(1.0f) // 1.0 = normal, 1.5 = high contrast
    val brightnessValue = MutableStateFlow(0.0f) // 0.0 = normal, 30.0 = active highlight
    val rotationDegrees = MutableStateFlow(0f)

    // Speech-to-text Dictation State
    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    // Results from pipeline
    private val _pipelineProgress = MutableStateFlow("")
    val pipelineProgress: StateFlow<String> = _pipelineProgress.asStateFlow()

    private val _solvedQuestionText = MutableStateFlow("")
    val solvedQuestionText: StateFlow<String> = _solvedQuestionText.asStateFlow()

    private val _solvedSubject = MutableStateFlow("")
    val solvedSubject: StateFlow<String> = _solvedSubject.asStateFlow()

    private val _optimizedQueryUsed = MutableStateFlow("")
    val optimizedQueryUsed: StateFlow<String> = _optimizedQueryUsed.asStateFlow()

    private val _videoResults = MutableStateFlow<List<VideoDetails>>(emptyList())
    val videoResults: StateFlow<List<VideoDetails>> = _videoResults.asStateFlow()

    private val _pipelineError = MutableStateFlow<String?>(null)
    val pipelineError: StateFlow<String?> = _pipelineError.asStateFlow()

    // Shared Flow for toast alerts or events
    private val _eventFlow = MutableSharedFlow<String>()
    val eventFlow: SharedFlow<String> = _eventFlow.asSharedFlow()

    fun navigateTo(screen: AppScreen) {
        _currentScreen.value = screen
    }

    fun selectHistoryItem(item: HistoryItem) {
        _solvedQuestionText.value = item.recognizedText
        _solvedSubject.value = item.subject
        _optimizedQueryUsed.value = item.queryUsed
        _pipelineError.value = null

        viewModelScope.launch {
            _currentScreen.value = AppScreen.Loading
            _pipelineProgress.value = "Fetching YouTube results for ${item.subject}..."
            val candidates = LearnLensNetwork.searchYouTubeVideos(item.queryUsed)
            _pipelineProgress.value = "AI relevance ranking..."
            val ranked = LearnLensNetwork.analyzeAndRankVideos(item.recognizedText, item.subject, candidates)
            _videoResults.value = ranked
            _currentScreen.value = AppScreen.Results
        }
    }

    fun setCapturedImage(bitmap: Bitmap) {
        _capturedBitmap.value = bitmap
        contrastValue.value = 1.0f
        brightnessValue.value = 0.0f
        rotationDegrees.value = 0f
        applyImageTuning()
        _currentScreen.value = AppScreen.CropEnhance
    }

    fun applyImageTuning() {
        val base = _capturedBitmap.value ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val tuned = adjustBitmap(base, contrastValue.value, brightnessValue.value, rotationDegrees.value)
            _processedBitmap.value = tuned
        }
    }

    private fun adjustBitmap(src: Bitmap, contrast: Float, brightness: Float, rotation: Float): Bitmap {
        var width = src.width
        var height = src.height

        // Rotate dimensions if needed
        val isSwapped = (rotation % 180f != 0f)
        val outWidth = if (isSwapped) height else width
        val outHeight = if (isSwapped) width else height

        val result = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)

        val paint = Paint()
        // Color Matrix for Contrast and Brightness filters
        val cm = ColorMatrix(floatArrayOf(
            contrast, 0f, 0f, 0f, brightness,
            0f, contrast, 0f, 0f, brightness,
            0f, 0f, contrast, 0f, brightness,
            0f, 0f, 0f, 1f, 0f
        ))
        paint.colorFilter = ColorMatrixColorFilter(cm)

        canvas.save()
        canvas.translate(outWidth / 2f, outHeight / 2f)
        canvas.rotate(rotation)
        canvas.drawBitmap(src, -width / 2f, -height / 2f, paint)
        canvas.restore()

        return result
    }

    fun triggerVoiceInputMock() {
        viewModelScope.launch {
            _isRecordingVoice.value = true
            _eventFlow.emit("Listening for voice questions...")
            kotlinx.coroutines.delay(2500)
            _isRecordingVoice.value = false

            // Standard voice dictation examples helper
            val dictations = listOf(
                "How do you solve modern system of linear equations?",
                "Derive acceleration force equations under gravitational tilt",
                "Explain how cellular meiosis differs from mitosis division graphs"
            )
            val text = dictations.random()
            _eventFlow.emit("Heard: \"$text\"")

            // Solve text question directly!
            solveTextQuestion(text)
        }
    }

    fun solveTextQuestion(question: String) {
        viewModelScope.launch {
            _currentScreen.value = AppScreen.Loading
            _pipelineError.value = null
            _videoResults.value = emptyList()

            _pipelineProgress.value = "AI analyzing question & detecting subject..."
            val result = repository.processAndSolveQuestion(bitmap = null, textFallback = question)

            handleSolveResult(result)
        }
    }

    fun solveCroppedImage() {
        val bitmap = _processedBitmap.value ?: _capturedBitmap.value ?: return
        viewModelScope.launch {
            _currentScreen.value = AppScreen.Loading
            _pipelineError.value = null
            _videoResults.value = emptyList()

            _pipelineProgress.value = "AI executing Optical Character Recognition..."
            val result = repository.processAndSolveQuestion(bitmap = bitmap, textFallback = "Image Scanned Question Solver")

            handleSolveResult(result)
        }
    }

    private fun handleSolveResult(result: SolveResult) {
        when (result) {
            is SolveResult.Success -> {
                _solvedQuestionText.value = result.originalText
                _solvedSubject.value = result.subject
                _optimizedQueryUsed.value = result.queryUsed
                _videoResults.value = result.videos
                _currentScreen.value = AppScreen.Results
            }
            is SolveResult.Failure -> {
                _pipelineError.value = result.errorMsg
                _currentScreen.value = AppScreen.Home
                viewModelScope.launch {
                    _eventFlow.emit("Error: ${result.errorMsg}")
                }
            }
        }
    }

    // Bookmarking mechanics
    fun toggleBookmark(video: VideoDetails) {
        viewModelScope.launch {
            val bookmarked = isVideoBookmarked(video.videoId)
            if (bookmarked) {
                repository.removeBookmark(video.videoId)
                _eventFlow.emit("Saved explanation removed")
            } else {
                repository.addBookmark(video)
                _eventFlow.emit("Explanation saved to Bookmarks")
            }
        }
    }

    suspend fun isVideoBookmarked(videoId: String): Boolean {
        return repository.bookmarks.stateIn(viewModelScope).value.any { it.videoId == videoId }
    }

    fun deleteHistoryItem(id: Int) {
        viewModelScope.launch {
            repository.deleteHistoryItem(id)
            _eventFlow.emit("History item deleted")
        }
    }

    fun removeSavedExplanation(videoId: String) {
        viewModelScope.launch {
            repository.removeBookmark(videoId)
            _eventFlow.emit("Bookmark removed")
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _eventFlow.emit("All history cleared")
        }
    }
}
