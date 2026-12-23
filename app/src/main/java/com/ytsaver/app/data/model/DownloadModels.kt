package com.ytsaver.app.data.model

import com.ytsaver.app.core.MediaPlatform
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class DownloadStatus {
    QUEUED,
    WAITING_WIFI,
    DOWNLOADING,
    PROCESSING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELED
}

@Serializable
data class DownloadRequestSpec(
    val sourceUrl: String,
    val videoId: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String?,
    val platform: MediaPlatform,
    val durationSeconds: Long,
    val outputType: MediaOutputType,
    val qualityLabel: String,          // e.g. "1080p" or "MP3 320k"
    val formatSelector: String,        // yt-dlp -f selector
    val tiktokNoWatermark: Boolean = true,
    val isFragment: Boolean = false,
    val fragmentStartSec: Long = 0L,
    val fragmentEndSec: Long = 0L,
    val subtitleLang: String? = null,
    val embedSubtitles: Boolean = true,
    val estimatedBytes: Long = 0L
)

@Serializable
data class DownloadTask(
    val id: String = UUID.randomUUID().toString(),
    val spec: DownloadRequestSpec,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progressPercent: Float = 0f,
    val speedText: String = "",
    val etaSeconds: Long = -1L,
    val statusDetail: String = "",
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class HistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val author: String,
    val platform: MediaPlatform,
    val outputType: MediaOutputType,
    val qualityLabel: String,
    val fileUri: String,
    val fileName: String,
    val mimeType: String,
    val thumbnailUrl: String?,
    val fileSizeBytes: Long,
    val durationSeconds: Long,
    val isFragment: Boolean = false,
    val fragmentRange: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)
