package com.ytsaver.app.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

object FormatUtils {

    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val hrs = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return if (hrs > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatFullHms(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val hrs = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    }

    fun parseHmsToSeconds(input: String): Long? {
        val parts = input.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            2 -> parts[0] * 60L + parts[1]
            1 -> parts[0]
            else -> null
        }?.coerceAtLeast(0L)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "~"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun estimateSectionBytes(fullBytes: Long, totalDurationSec: Long, sectionDurationSec: Long): Long {
        if (fullBytes <= 0L || totalDurationSec <= 0L || sectionDurationSec <= 0L) return 0L
        val ratio = (sectionDurationSec.toDouble() / totalDurationSec.toDouble()).coerceIn(0.01, 1.0)
        return (fullBytes * ratio).roundToLong()
    }

    fun sanitizeFileName(raw: String, maxLen: Int = 96): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|\r\n\t]+"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
        return if (cleaned.isEmpty()) "yt_saver_media" else cleaned.take(maxLen).trim()
    }

    fun applyFilenameTemplate(
        template: String,
        title: String,
        uploader: String,
        quality: String,
        id: String
    ): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val effectiveTemplate = template.ifBlank { "{title}" }
        val replaced = effectiveTemplate
            .replace("{title}", title.ifBlank { "media" })
            .replace("{uploader}", uploader.ifBlank { "unknown" })
            .replace("{quality}", quality.ifBlank { "best" })
            .replace("{id}", id.ifBlank { "0" })
            .replace("{date}", dateStr)
        return sanitizeFileName(replaced)
    }
}
