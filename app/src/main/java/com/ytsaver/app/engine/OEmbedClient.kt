package com.ytsaver.app.engine

import com.ytsaver.app.core.MediaPlatform
import com.ytsaver.app.core.PlatformDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class OEmbedMetadata(
    val url: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String?,
    val platform: MediaPlatform
)

class OEmbedClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val cache = ConcurrentHashMap<String, OEmbedMetadata>()

    fun getCached(url: String): OEmbedMetadata? = cache[url.trim()]

    suspend fun fetch(rawUrl: String): OEmbedMetadata? = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        cache[url]?.let { return@withContext it }

        val platform = PlatformDetector.detect(url)
        val endpoint = buildEndpoint(url, platform) ?: return@withContext null

        val fetched = runCatching {
            val request = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string()?.takeIf { it.isNotBlank() } ?: return@runCatching null
                val json = JSONObject(body)
                val title = json.optString("title").trim()
                val author = json.optString("author_name").trim()
                var thumb = json.optString("thumbnail_url").trim().ifBlank { null }
                if (thumb == null && platform == MediaPlatform.YOUTUBE) {
                    thumb = extractYoutubeVideoId(url)?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
                }
                if (title.isBlank() && thumb == null) return@runCatching null
                OEmbedMetadata(
                    url = url,
                    title = title.ifBlank { platform.displayName },
                    author = author,
                    thumbnailUrl = thumb,
                    platform = platform
                )
            }
        }.getOrNull()

        if (fetched != null) {
            cache[url] = fetched
            return@withContext fetched
        }

        // Fast local fallback for YouTube thumbnail when offline/oEmbed throttled
        if (platform == MediaPlatform.YOUTUBE) {
            val ytId = extractYoutubeVideoId(url)
            if (ytId != null) {
                return@withContext OEmbedMetadata(
                    url = url,
                    title = "",
                    author = "",
                    thumbnailUrl = "https://i.ytimg.com/vi/$ytId/hqdefault.jpg",
                    platform = MediaPlatform.YOUTUBE
                )
            }
        }
        null
    }

    private fun buildEndpoint(url: String, platform: MediaPlatform): String? {
        val encoded = URLEncoder.encode(url, "UTF-8")
        return when (platform) {
            MediaPlatform.YOUTUBE -> "https://www.youtube.com/oembed?format=json&url=$encoded"
            MediaPlatform.SOUNDCLOUD -> "https://soundcloud.com/oembed?format=json&url=$encoded"
            MediaPlatform.TIKTOK -> "https://www.tiktok.com/oembed?url=$encoded"
            else -> null
        }
    }

    private fun extractYoutubeVideoId(url: String): String? {
        val patterns = listOf(
            Regex("""[?&]v=([A-Za-z0-9_-]{11})"""),
            Regex("""youtu\.be/([A-Za-z0-9_-]{11})"""),
            Regex("""youtube\.com/shorts/([A-Za-z0-9_-]{11})"""),
            Regex("""youtube\.com/live/([A-Za-z0-9_-]{11})""")
        )
        for (p in patterns) {
            val id = p.find(url)?.groupValues?.getOrNull(1)
            if (!id.isNullOrBlank()) return id
        }
        return null
    }
}
