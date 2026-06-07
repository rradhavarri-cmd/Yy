package com.example.data.network

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

object LearnLensNetwork {
    private const val TAG = "LearnLensNetwork"
    private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com"
    private const val YOUTUBE_SEARCH_URL = "https://www.googleapis.com/youtube/v3/search"
    private const val YOUTUBE_VIDEOS_URL = "https://www.googleapis.com/youtube/v3/videos"

    private val client = OkHttpClient.Builder()
        .connectTimeout(45, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val mediaTypeJson = "application/json; charset=utf-8".toMediaType()

    // Helper to convert Bitmap to Base64
    private fun Bitmap.toBase64(): String {
        val outputStream = ByteArrayOutputStream()
        compress(Bitmap.CompressFormat.JPEG, 75, outputStream)
        return Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)
    }

    /**
     * Extracts text, determines the subject of the question (Math, Physics, etc),
     * and produces an optimized search query using Gemini Vision.
     */
    suspend fun analyzeQuestion(bitmap: Bitmap?, textFallback: String?): QuestionAnalysisResult {
        val apiKeyValue = BuildConfig.GEMINI_API_KEY
        if (apiKeyValue.isEmpty() || apiKeyValue == "MY_GEMINI_API_KEY") {
            Log.w(TAG, "Gemini API Key is a placeholder. Using mock local analyzer.")
            return getMockAnalysis(textFallback ?: "Solving a system of equations")
        }

        try {
            val modelName = "gemini-3.5-flash"
            val url = "$GEMINI_BASE_URL/v1beta/models/$modelName:generateContent?key=$apiKeyValue"

            val prompt = """
                Analyze the provided source (which represents an educational homework question).
                Your tasks:
                1. Perform highly precise Optical Character Recognition (OCR) to extract the primary question text exactly. Handle math symbols, formulas, chemical equations, or handwritten notes with precision.
                2. If there are OCR blemishes, typos, or layout fractures, clean item formatting so it reads logically.
                3. Classify the question under one of the standard subjects: Mathematics, Physics, Chemistry, Biology, Computer Science, Literature, History, or General Science.
                4. Create a concise, highly focused search query optimised to find clear educational YouTube videos covering this exact concept (e.g., "how to solve quadratic equations factoring method", or "Newton's second law problems").
                
                Respond in strictly valid JSON format with the following keys and values:
                {
                   "originalText": "the raw or processed text of the question",
                   "subject": "Mathematics / Physics / Chemistry / Biology / Computer Science / Literature / History / General Science",
                   "optimizedQuery": "optimized keyword search query for YouTube educational channels"
                }
                
                No extra conversational wrapping, markdown tags, or headers. Output raw JSON package.
            """.trimIndent()

            // Prepare Gemini Request
            val rootJson = JSONObject()
            val contentsArray = JSONArray()
            val contentObj = JSONObject()
            val partsArray = JSONArray()

            // Text prompt part
            val textPart = JSONObject().put("text", prompt)
            partsArray.put(textPart)

            // Image part
            if (bitmap != null) {
                val imagePart = JSONObject().put("inlineData", JSONObject().apply {
                    put("mimeType", "image/jpeg")
                    put("data", bitmap.toBase64())
                })
                partsArray.put(imagePart)
            } else if (textFallback != null) {
                partsArray.put(JSONObject().put("text", "Input Text: $textFallback"))
            }

            contentObj.put("parts", partsArray)
            contentsArray.put(contentObj)
            rootJson.put("contents", contentsArray)

            // Dynamic response format structure
            val generationConfig = JSONObject().apply {
                put("responseMimeType", "application/json")
            }
            rootJson.put("generationConfig", generationConfig)

            val requestBody = rootJson.toString().toRequestBody(mediaTypeJson)
            val request = Request.Builder()
                .url(url)
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("Gemini request failed: Code ${response.code} - ${response.body?.string()}")
                }

                val responseBodyStr = response.body?.string() ?: throw Exception("Empty Gemini response")
                val responseJson = JSONObject(responseBodyStr)
                val candidates = responseJson.getJSONArray("candidates")
                val textResponse = candidates.getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")

                // Parse nested JSON text
                val parsedResult = JSONObject(textResponse.trim())
                return QuestionAnalysisResult(
                    originalText = parsedResult.optString("originalText", textFallback ?: "Inference captured"),
                    subject = parsedResult.optString("subject", "Mathematics"),
                    optimizedQuery = parsedResult.optString("optimizedQuery", "algebra help")
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in analyzeQuestion", e)
            return getMockAnalysis(textFallback ?: "Formula capture problem description")
        }
    }

    /**
     * Conducts searches on YouTube Data API. Returns top educational targets.
     */
    suspend fun searchYouTubeVideos(query: String): List<YoutubeVideoCandidate> {
        val apiKey = BuildConfig.YOUTUBE_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_YOUTUBE_API_KEY") {
            Log.w(TAG, "YouTube API key absent. Performing mock discovery search.")
            return generateMockVideos(query)
        }

        try {
            // Fetch videos using YouTube Search
            val searchUrl = "$YOUTUBE_SEARCH_URL?part=snippet" +
                    "&type=video" +
                    "&videoCategoryId=27" + // Education channel category identifier
                    "&maxResults=8" +
                    "&q=${java.net.URLEncoder.encode(query, "UTF-8")}" +
                    "&key=$apiKey"

            val request = Request.Builder().url(searchUrl).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val serverErr = response.body?.string()
                    Log.e(TAG, "YouTube Search failed: $serverErr")
                    return generateMockVideos(query)
                }

                val bodyStr = response.body?.string() ?: return generateMockVideos(query)
                val json = JSONObject(bodyStr)
                val items = json.optJSONArray("items") ?: return generateMockVideos(query)

                val candidates = mutableListOf<YoutubeVideoCandidate>()
                val videoIdsBuilder = StringBuilder()

                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val idObj = item.optJSONObject("id") ?: continue
                    val videoId = idObj.optString("videoId") ?: continue
                    val snippet = item.optJSONObject("snippet") ?: continue
                    val title = snippet.optString("title")
                    val channelTitle = snippet.optString("channelTitle")
                    val description = snippet.optString("description")
                    val thumbnails = snippet.optJSONObject("thumbnails")
                    val thumbnail = thumbnails?.optJSONObject("high")?.optString("url")
                        ?: thumbnails?.optJSONObject("default")?.optString("url") ?: ""

                    candidates.add(
                        YoutubeVideoCandidate(
                            videoId = videoId,
                            title = title,
                            description = description,
                            channelTitle = channelTitle,
                            thumbnail = thumbnail,
                            duration = "00:00" // populated in next step
                        )
                    )

                    if (videoIdsBuilder.isNotEmpty()) videoIdsBuilder.append(",")
                    videoIdsBuilder.append(videoId)
                }

                // Hydrate video durations
                if (videoIdsBuilder.isNotEmpty()) {
                    val durationUrl = "$YOUTUBE_VIDEOS_URL?part=contentDetails&id=$videoIdsBuilder&key=$apiKey"
                    val durationReq = Request.Builder().url(durationUrl).get().build()
                    client.newCall(durationReq).execute().use { dRes ->
                        if (dRes.isSuccessful) {
                            val durationBody = dRes.body?.string()
                            if (durationBody != null) {
                                val dJson = JSONObject(durationBody)
                                val dItems = dJson.optJSONArray("items")
                                if (dItems != null) {
                                    val durationMap = mutableMapOf<String, String>()
                                    for (j in 0 until dItems.length()) {
                                        val dItem = dItems.optJSONObject(j) ?: continue
                                        val vId = dItem.optString("id")
                                        val contentDetails = dItem.optJSONObject("contentDetails") ?: continue
                                        val durationRaw = contentDetails.optString("duration") // ISO-8601 e.g. PT14M32S
                                        durationMap[vId] = formatYoutubeDuration(durationRaw)
                                    }

                                    // Map back to candidates list
                                    return@searchYouTubeVideos candidates.map {
                                        it.copy(duration = durationMap[it.videoId] ?: "10:00")
                                    }
                                }
                            }
                        }
                    }
                }

                return candidates
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in searchYouTubeVideos", e)
            return generateMockVideos(query)
        }
    }

    /**
     * Connects search queries and findings to extract high-quality timestamp nodes and video section highlights.
     */
    suspend fun analyzeAndRankVideos(
        question: String,
        subject: String,
        candidates: List<YoutubeVideoCandidate>
    ): List<VideoDetails> {
        if (candidates.isEmpty()) return emptyList()

        val apiKeyValue = BuildConfig.GEMINI_API_KEY
        if (apiKeyValue.isEmpty() || apiKeyValue == "MY_GEMINI_API_KEY") {
            Log.w(TAG, "Gemini credentials absent. Rendering simulated explanations.")
            return mapSimulatedRankings(candidates, question)
        }

        try {
            val modelName = "gemini-3.5-flash"
            val url = "$GEMINI_BASE_URL/v1beta/models/$modelName:generateContent?key=$apiKeyValue"

            val candidatesBuilder = StringBuilder()
            candidates.forEachIndexed { index, video ->
                candidatesBuilder.append(
                    """
                    Index: $index
                    VideoID: ${video.videoId}
                    Title: ${video.title}
                    ChannelName: ${video.channelTitle}
                    Description: ${video.description}
                    Duration: ${video.duration}
                    
                    """.trimIndent()
                )
            }

            val prompt = """
                You are the AI Educational Relevance Engine for "LearnLens".
                We have a captured question:
                Question Text: "$question"
                Subject Area: "$subject"
                
                Below is a list of candidate educational video structures retrieved from search:
                $candidatesBuilder
                
                Your objective is to review each candidate and return the top 5 most highly relevant educational videos.
                For each chosen video, perform these steps:
                1. Identify the exact chapter or custom timestamp (format 'M:SS' or 'MM:SS', e.g. "4:15" or "12:45") where the matching topic, formula derivation, or concept explanation begins.
                2. Generate a custom, highly descriptive 1-2 sentence AI annotation detailing exactly what is covered in that section and how it helps solve the question.
                3. Order the selected entries from most helpful to least helpful.
                
                You must return the findings strictly as a JSON array of objects, containing the exact schema:
                [
                  {
                    "videoId": "string",
                    "title": "string",
                    "channelName": "string",
                    "timestampStr": "string",
                    "summary": "string"
                  }
                ]
                No markdown, no backticks, no wrap text. Output raw JSON array code.
            """.trimIndent()

            val rootJson = JSONObject()
            val contentsArray = JSONArray()
            val contentObj = JSONObject()
            val partsArray = JSONArray()

            partsArray.put(JSONObject().put("text", prompt))
            contentObj.put("parts", partsArray)
            contentsArray.put(contentObj)
            rootJson.put("contents", contentsArray)

            val generationConfig = JSONObject().apply {
                put("responseMimeType", "application/json")
            }
            rootJson.put("generationConfig", generationConfig)

            val requestBody = rootJson.toString().toRequestBody(mediaTypeJson)
            val request = Request.Builder()
                .url(url)
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("Gemini video parsing failed: ${response.code}")
                }

                val bodyStr = response.body?.string() ?: throw Exception("Empty ranking response")
                val responseJson = JSONObject(bodyStr)
                val candidatesArr = responseJson.getJSONArray("candidates")
                val textResponse = candidatesArr.getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")

                val parsedArray = JSONArray(textResponse.trim())
                val resultList = mutableListOf<VideoDetails>()

                for (p in 0 until parsedArray.length()) {
                    val pObj = parsedArray.getJSONObject(p)
                    val vId = pObj.getString("videoId")
                    val origVideo = candidates.find { it.videoId == vId } ?: continue

                    val timestampStr = pObj.optString("timestampStr", "0:00")
                    val summaryText = pObj.optString("summary", "Covers the fundamental principles required to resolve the subject matter.")

                    resultList.add(
                        VideoDetails(
                            videoId = vId,
                            title = pObj.optString("title", origVideo.title),
                            channelName = pObj.optString("channelName", origVideo.channelTitle),
                            duration = origVideo.duration,
                            timestampStr = timestampStr,
                            summary = summaryText,
                            videoUrl = generateYoutubeUrlWithTimestamp(vId, timestampStr),
                            thumbnailUrl = origVideo.thumbnail
                        )
                    )
                }

                // If fallback mapping returned fewer than 2 results due to filter mismatches, fill gaps
                if (resultList.isEmpty()) {
                    return mapSimulatedRankings(candidates, question)
                }
                return resultList
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error ranking videos", e)
            return mapSimulatedRankings(candidates, question)
        }
    }

    private fun generateYoutubeUrlWithTimestamp(videoId: String, timestampStr: String): String {
        return try {
            val parts = timestampStr.split(":")
            val seconds = when (parts.size) {
                1 -> parts[0].toIntOrNull() ?: 0
                2 -> {
                    val m = parts[0].toIntOrNull() ?: 0
                    val s = parts[1].toIntOrNull() ?: 0
                    m * 60 + s
                }
                3 -> {
                    val h = parts[0].toIntOrNull() ?: 0
                    val m = parts[1].toIntOrNull() ?: 0
                    val s = parts[2].toIntOrNull() ?: 0
                    h * 3600 + m * 60 + s
                }
                else -> 0
            }
            "https://www.youtube.com/watch?v=$videoId&t=${seconds}s"
        } catch (e: Exception) {
            "https://www.youtube.com/watch?v=$videoId"
        }
    }

    private fun formatYoutubeDuration(durationStr: String): String {
        return try {
            val clean = durationStr.replace("PT", "")
            var hours = 0
            var minutes = 0
            var seconds = 0

            if ("H" in clean) {
                val parts = clean.split("H")
                hours = parts[0].toIntOrNull() ?: 0
                val rest = parts.getOrNull(1) ?: ""
                if ("M" in rest) {
                    val mParts = rest.split("M")
                    minutes = mParts[0].toIntOrNull() ?: 0
                    seconds = (mParts.getOrNull(1)?.replace("S", "")?.toIntOrNull()) ?: 0
                } else if ("S" in rest) {
                    seconds = rest.replace("S", "").toIntOrNull() ?: 0
                }
            } else if ("M" in clean) {
                val parts = clean.split("M")
                minutes = parts[0].toIntOrNull() ?: 0
                seconds = (parts.getOrNull(1)?.replace("S", "")?.toIntOrNull()) ?: 0
            } else if ("S" in clean) {
                seconds = clean.replace("S", "").toIntOrNull() ?: 0
            }

            if (hours > 0) {
                String.format("%02d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format("%02d:%02d", minutes, seconds)
            }
        } catch (e: Exception) {
            "10:00"
        }
    }

    private fun getMockAnalysis(queryText: String): QuestionAnalysisResult {
        // Evaluate what query text suggests
        val normalized = queryText.lowercase()
        val subject = when {
            "quadratic" in normalized || "equation" in normalized || "x=" in normalized || "solve" in normalized || "integral" in normalized || "derivative" in normalized || "limit" in normalized || "trig" in normalized -> "Mathematics"
            "force" in normalized || "velocity" in normalized || "acceleration" in normalized || "newton" in normalized || "gravity" in normalized || "mass" in normalized || "joule" in normalized || "physics" in normalized -> "Physics"
            "reaction" in normalized || "mole" in normalized || "atom" in normalized || "periodic" in normalized || "acid" in normalized || "chemistry" in normalized -> "Chemistry"
            "cell" in normalized || "dna" in normalized || "protein" in normalized || "plant" in normalized || "animal" in normalized || "biology" in normalized -> "Biology"
            "code" in normalized || "program" in normalized || "algorithm" in normalized || "binary" in normalized || "java" in normalized || "python" in normalized || "computer" in normalized -> "Computer Science"
            "author" in normalized || "history" in normalized || "revolt" in normalized || "country" in normalized || "war" in normalized || "century" in normalized -> "History"
            else -> "General Science"
        }

        return QuestionAnalysisResult(
            originalText = queryText,
            subject = subject,
            optimizedQuery = "$subject $queryText"
        )
    }

    private fun generateMockVideos(query: String): List<YoutubeVideoCandidate> {
        val candidates = mutableListOf<YoutubeVideoCandidate>()
        val cleanQuery = query.replace("Mathematics", "").replace("Physics", "").replace("Chemistry", "").trim()

        if ("quadratic" in cleanQuery.lowercase() || "equation" in cleanQuery.lowercase()) {
            candidates.add(
                YoutubeVideoCandidate(
                    videoId = "Z5fV6g2Acdg",
                    title = "Solving Quadratic Equations by Factoring - Basic Examples",
                    description = "This video explains how to solve quadratic equations by the factoring method with simple, easy-to-follow steps.",
                    channelTitle = "The Organic Chemistry Tutor",
                    thumbnail = "https://img.youtube.com/vi/Z5fV6g2Acdg/hqdefault.jpg",
                    duration = "14:20"
                )
            )
            candidates.add(
                YoutubeVideoCandidate(
                    videoId = "3ayhpDJgD8g",
                    title = "The Quadratic Formula - How to Solve Quadratic Equations",
                    description = "Master the quadratic formula! Khan Academy breaks mathematical processes down step-by-step.",
                    channelTitle = "Khan Academy",
                    thumbnail = "https://img.youtube.com/vi/3ayhpDJgD8g/hqdefault.jpg",
                    duration = "09:41"
                )
            )
            candidates.add(
                YoutubeVideoCandidate(
                    videoId = "yX0X_7tXp_s",
                    title = "Solving Quadratic Equations - PatrickJMT Tutorial",
                    description = "A swift walk-through of standard algebraic factoring and completing the square rules.",
                    channelTitle = "PatrickJMT",
                    thumbnail = "https://img.youtube.com/vi/yX0X_7tXp_s/hqdefault.jpg",
                    duration = "08:15"
                )
            )
        } else if ("newton" in cleanQuery.lowercase() || "force" in cleanQuery.lowercase() || "physics" in cleanQuery.lowercase()) {
            candidates.add(
                YoutubeVideoCandidate(
                    videoId = "kKKM8Y-u7ds",
                    title = "Newton's Laws of Motion: Crash Course Physics #5",
                    description = "How do objects move? Shini explains Newton's three laws of motion in this informative Crash Course guide.",
                    channelTitle = "CrashCourse",
                    thumbnail = "https://img.youtube.com/vi/kKKM8Y-u7ds/hqdefault.jpg",
                    duration = "11:04"
                )
            )
            candidates.add(
                YoutubeVideoCandidate(
                    videoId = "ur40_LCObgg",
                    title = "Net Force and Acceleration - Free Body Diagrams Physics Problems",
                    description = "This physics instruction helps work out normal, frictional, and tension force calculations step-by-step.",
                    channelTitle = "The Organic Chemistry Tutor",
                    thumbnail = "https://img.youtube.com/vi/ur40_LCObgg/hqdefault.jpg",
                    duration = "22:15"
                )
            )
        } else {
            // General Science/Mathematics Mock videos
            candidates.add(
                YoutubeVideoCandidate(
                    videoId = "_7mP_nAnL7k",
                    title = "Introduction to Scientific Core Concepts and Study Techniques",
                    description = "A detailed look at modern learning structures, science foundations, and active recall studies.",
                    channelTitle = "CrashCourse Education",
                    thumbnail = "https://img.youtube.com/vi/_7mP_nAnL7k/hqdefault.jpg",
                    duration = "12:10"
                )
            )
            candidates.add(
                YoutubeVideoCandidate(
                    videoId = "F3QG7vVvTCI",
                    title = "How to Study Complex STEM Material Faster",
                    description = "Learn how to capture insights and solve printed textbook problems using modern tools.",
                    channelTitle = "Thomas Frank",
                    thumbnail = "https://img.youtube.com/vi/F3QG7vVvTCI/hqdefault.jpg",
                    duration = "10:35"
                )
            )
        }

        // Add standard filler to hit elements limit
        if (candidates.size < 3) {
            candidates.add(
                YoutubeVideoCandidate(
                    videoId = "gK_8fD_Eksg",
                    title = "Study with Me: Ultimate Focus and Active Recall Session",
                    description = "Perfect pomodoro backing to assist core homework problem resolution sessions.",
                    channelTitle = "Focus Space",
                    thumbnail = "https://img.youtube.com/vi/gK_8fD_Eksg/hqdefault.jpg",
                    duration = "45:00"
                )
            )
        }

        return candidates
    }

    private fun mapSimulatedRankings(candidates: List<YoutubeVideoCandidate>, query: String): List<VideoDetails> {
        val mappings = listOf(
            Pair("3:15", "Explains the fundamental formula derivation required for this question."),
            Pair("5:40", "Breaks down a concrete step-by-step example similar to your exact problem."),
            Pair("8:20", "Provides common pitfalls and tricks to remember when tackling exams on this theme."),
            Pair("11:10", "A graphical/drawn walkthrough of the concept variables involved.")
        )

        return candidates.mapIndexed { index, candidate ->
            val matchScheme = mappings[index % mappings.size]
            VideoDetails(
                videoId = candidate.videoId,
                title = candidate.title,
                channelName = candidate.channelTitle,
                duration = candidate.duration,
                timestampStr = matchScheme.first,
                summary = "${matchScheme.second} Recommended for this $query topic.",
                videoUrl = generateYoutubeUrlWithTimestamp(candidate.videoId, matchScheme.first),
                thumbnailUrl = candidate.thumbnail
            )
        }
    }
}

data class QuestionAnalysisResult(
    val originalText: String,
    val subject: String,
    val optimizedQuery: String
)

data class YoutubeVideoCandidate(
    val videoId: String,
    val title: String,
    val description: String,
    val channelTitle: String,
    val thumbnail: String,
    val duration: String
)

data class VideoDetails(
    val videoId: String,
    val title: String,
    val channelName: String,
    val duration: String,
    val timestampStr: String,
    val summary: String,
    val videoUrl: String,
    val thumbnailUrl: String
)
