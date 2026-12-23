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
enum class DownloadStage {
    PREPARING,
    FETCHING_INFO,
    DOWNLOADING,
    CUTTING_FRAGMENT,
    MERGING_FFMPEG,
    EXTRACTING_AUDIO,
    EMBEDDING_METADATA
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
    val qualityLabel: String,          // e.g. "1080p", "M4A", "MP3 320k"
    val formatSelector: String,        // yt-dlp -f selector
    val tiktokNoWatermark: Boolean = true,
    val isFragment: Boolean = false,
    val fragmentStartSec: Long = 0L,
    val fragmentEndSec: Long = 0L,
    val preciseFragmentCut: Boolean = false,
    val subtitleLang: String? = null,
    val embedSubtitles: Boolean = true,
    val estimatedBytes: Long = 0L,
    val infoJsonPath: String? = null
)

@Serializable
data class DownloadTask(
    val id: String = UUID.randomUUID().toString(),
    val spec: DownloadRequestSpec,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progressPercent: Float = -1f,
    val stage: DownloadStage = DownloadStage.PREPARING,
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
