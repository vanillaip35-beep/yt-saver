package com.ytsaver.app.core

import android.net.Uri
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable

@Serializable
enum class MediaPlatform(
    val displayName: String,
    val shortCode: String,
    val accentHex: Long
) {
    YOUTUBE("YouTube", "YT", 0xFFFF1744),
    TIKTOK("TikTok", "TT", 0xFF00F2EA),
    INSTAGRAM("Instagram", "IG", 0xFFE1306C),
    FACEBOOK("Facebook", "FB", 0xFF1877F2),
    X_TWITTER("X / Twitter", "X", 0xFF1DA1F2),
    VIMEO("Vimeo", "VM", 0xFF1AB7EA),
    REDDIT("Reddit", "RD", 0xFFFF4500),
    SOUNDCLOUD("SoundCloud", "SC", 0xFFFF5500),
    TWITCH("Twitch", "TW", 0xFF9146FF),
    OTHER("Web Media", "WEB", 0xFF00F0FF);

    val accentColor: Color
        get() = Color(accentHex)
}

object PlatformDetector {

    private val urlRegex = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)

    fun extractFirstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return urlRegex.find(text.trim())?.value?.trimEnd('.', ',', ')', ']')
    }

    fun isValidUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) return false
        val host = runCatching { Uri.parse(trimmed).host }.getOrNull()
        return !host.isNullOrBlank() && host.contains('.')
    }

    fun detect(url: String?, extractorKey: String? = null): MediaPlatform {
        val host = runCatching { Uri.parse(url.orEmpty().trim()).host?.lowercase().orEmpty() }
            .getOrDefault("")
        val key = extractorKey.orEmpty().lowercase()

        return when {
            host.contains("youtube.com") || host.contains("youtu.be") ||
                host.contains("youtube-nocookie.com") || key.contains("youtube") -> MediaPlatform.YOUTUBE
            host.contains("tiktok.com") || key.contains("tiktok") -> MediaPlatform.TIKTOK
            host.contains("instagram.com") || host.contains("instagr.am") ||
                key.contains("instagram") -> MediaPlatform.INSTAGRAM
            host.contains("facebook.com") || host.contains("fb.watch") ||
                host.contains("fb.com") || key.contains("facebook") -> MediaPlatform.FACEBOOK
            host == "x.com" || host.endsWith(".x.com") || host.contains("twitter.com") ||
                host == "t.co" || key.contains("twitter") -> MediaPlatform.X_TWITTER
            host.contains("vimeo.com") || key.contains("vimeo") -> MediaPlatform.VIMEO
            host.contains("reddit.com") || host.contains("redd.it") ||
                key.contains("reddit") -> MediaPlatform.REDDIT
            host.contains("soundcloud.com") || key.contains("soundcloud") -> MediaPlatform.SOUNDCLOUD
            host.contains("twitch.tv") || key.contains("twitch") -> MediaPlatform.TWITCH
            else -> MediaPlatform.OTHER
        }
    }
}
