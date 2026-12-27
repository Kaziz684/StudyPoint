package com.example.studypoint

import android.util.Log
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.net.HttpURLConnection
import java.net.URL

// ==========================================
// 1. YouTube Data API v3 Response Models
// ==========================================

data class YouTubeSearchResponse(
    @SerializedName("items") val items: List<YouTubeSearchItem>? = null
)

data class YouTubeSearchItem(
    @SerializedName("id") val id: YouTubeSearchId? = null,
    @SerializedName("snippet") val snippet: YouTubeSnippet? = null
)

data class YouTubeSearchId(
    @SerializedName("kind") val kind: String? = null,
    @SerializedName("videoId") val videoId: String? = null
)

data class YouTubePlaylistResponse(
    @SerializedName("items") val items: List<YouTubePlaylistItem>? = null
)

data class YouTubePlaylistItem(
    @SerializedName("snippet") val snippet: YouTubeSnippet? = null
)

data class YouTubeSnippet(
    @SerializedName("title") val title: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("publishedAt") val publishedAt: String? = null,
    @SerializedName("channelTitle") val channelTitle: String? = null,
    @SerializedName("thumbnails") val thumbnails: YouTubeThumbnailsContainer? = null,
    @SerializedName("resourceId") val resourceId: YouTubeResourceId? = null
)

data class YouTubeResourceId(
    @SerializedName("kind") val kind: String? = null,
    @SerializedName("videoId") val videoId: String? = null
)

data class YouTubeThumbnailsContainer(
    @SerializedName("default") val default: YouTubeThumbnail? = null,
    @SerializedName("medium") val medium: YouTubeThumbnail? = null,
    @SerializedName("high") val high: YouTubeThumbnail? = null,
    @SerializedName("maxres") val maxres: YouTubeThumbnail? = null
)

data class YouTubeThumbnail(
    @SerializedName("url") val url: String? = null,
    @SerializedName("width") val width: Int? = null,
    @SerializedName("height") val height: Int? = null
)

// ==========================================
// 2. Clean Educational Video Domain Model
// ==========================================

data class YouTubeVideo(
    val id: String,
    val title: String,
    val description: String,
    val thumbnailUrl: String,
    val channelTitle: String,
    val publishedAt: String,
    val durationLabel: String = "Lecture"
) {
    val videoUrl: String
        get() = "https://www.youtube.com/watch?v=$id"
}

// ==========================================
// 3. Retrofit API Interface
// ==========================================

interface YouTubeApiService {

    @GET("search")
    suspend fun getChannelVideos(
        @Query("part") part: String = "snippet",
        @Query("channelId") channelId: String,
        @Query("order") order: String = "date",
        @Query("type") type: String = "video",
        @Query("maxResults") maxResults: Int = 12,
        @Query("key") apiKey: String
    ): Response<YouTubeSearchResponse>

    @GET("playlistItems")
    suspend fun getPlaylistVideos(
        @Query("part") part: String = "snippet",
        @Query("playlistId") playlistId: String,
        @Query("maxResults") maxResults: Int = 12,
        @Query("key") apiKey: String
    ): Response<YouTubePlaylistResponse>

    companion object {
        private const val BASE_URL = "https://www.googleapis.com/youtube/v3/"

        fun create(): YouTubeApiService {
            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(YouTubeApiService::class.java)
        }
    }
}

// ==========================================
// 4. Robust YouTube Repository with Fallback
// ==========================================

object YouTubeRepository {
    private const val TAG = "YouTubeRepository"
    private val api: YouTubeApiService by lazy { YouTubeApiService.create() }

    /**
     * Curated fallback list of PCTB Educational Lectures
     * Guaranteed to display immediately even if offline or API key is not yet provided.
     */
    // Real public videos from Al Samad Academy Bwp, Biology/Maths/
    // Chemistry/Physics only (owner rule 2026-12-27). Shown instantly
    // and used as fallback when the channel feed cannot load.
    val sampleLectures: List<YouTubeVideo> = listOf(
        YouTubeVideo("Mc0ZfmBLs_w","10th Class Physics - 10 Most Important MCQs | Board Exam 2027","Physics MCQs with full solutions.","https://i.ytimg.com/vi/Mc0ZfmBLs_w/hqdefault.jpg","Al Samad Academy Bwp","2026","Physics"),
        YouTubeVideo("BWGUrdJnULk","10th Class Math Trigonometry Formulas + Solved Examples | Board Exam 2027","Intro to Trigonometry with solved examples.","https://i.ytimg.com/vi/BWGUrdJnULk/hqdefault.jpg","Al Samad Academy Bwp","2026","Maths"),
        YouTubeVideo("QSgdhMI8rh4","12th Class Chemistry Pairing Scheme 2027 | Complete Paper Pattern","Chemistry paper pattern and pairing scheme.","https://i.ytimg.com/vi/QSgdhMI8rh4/hqdefault.jpg","Al Samad Academy Bwp","2026","Chemistry")
    )

    /**
     * Fetches latest videos dynamically from the YouTube Channel.
     * Uses BuildConfig.YOUTUBE_API_KEY and BuildConfig.YOUTUBE_CHANNEL_ID.
     * Falls back to sample educational lectures when keys are empty or on network error.
     */
    // Channel of Al Samad Academy Bwp. The public RSS feed needs no
    // API key: CI builds had empty YOUTUBE_API_KEY/CHANNEL_ID (no
    // local.properties), so the old API path never loaded real videos.
    private const val CHANNEL_ID = "UCJTpN8pbrSR-Bp9rBQTcj9A"
    private val subjectWords = listOf("biology","maths","math","chemistry","physics")
    private fun subjectOf(title: String): String? {
        val t = title.lowercase()
        return when {
            "biology" in t -> "Biology"
            "chemistry" in t -> "Chemistry"
            "physics" in t -> "Physics"
            "math" in t -> "Maths"
            else -> null
        }
    }

    suspend fun fetchLatestVideos(
        apiKey: String = BuildConfig.YOUTUBE_API_KEY,
        channelId: String = BuildConfig.YOUTUBE_CHANNEL_ID
    ): List<YouTubeVideo> = withContext(Dispatchers.IO) {
        // 1) Public channel RSS: latest public uploads, no key needed.
        try {
            val conn = URL("https://www.youtube.com/feeds/videos.xml?channel_id=$CHANNEL_ID")
                .openConnection() as HttpURLConnection
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "StudyPoint Android")
            val xml = conn.inputStream.bufferedReader().readText()
            val videos = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)
                .findAll(xml).mapNotNull { m ->
                    val e = m.groupValues[1]
                    val id = Regex("<yt:videoId>([^<]+)</yt:videoId>").find(e)?.groupValues?.get(1)
                    val title = Regex("<title>([^<]+)</title>").find(e)?.groupValues?.get(1)
                        ?.replace("&amp;","&")?.replace("&quot;", "\"").orEmpty()
                    val subject = subjectOf(title)
                    if (id.isNullOrBlank() || subject == null) null else YouTubeVideo(
                        id = id, title = title, description = "",
                        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                        channelTitle = "Al Samad Academy Bwp",
                        publishedAt = Regex("<published>([^<]+)</published>").find(e)
                            ?.groupValues?.get(1)?.take(10) ?: "Recent",
                        durationLabel = subject
                    )
                }.toList()
            if (videos.isNotEmpty()) return@withContext videos
        } catch (e: Exception) {
            Log.w(TAG, "Channel RSS failed: ${e.message}")
        }
        // 2) Fallback: real curated videos above.
        sampleLectures
    }
}
