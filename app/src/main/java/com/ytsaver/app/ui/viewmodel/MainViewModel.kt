package com.ytsaver.app.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yausername.youtubedl_android.YoutubeDL
import com.ytsaver.app.R
import com.ytsaver.app.YtSaverApplication
import com.ytsaver.app.core.ErrorMapper
import com.ytsaver.app.core.FormatUtils
import com.ytsaver.app.core.FriendlyError
import com.ytsaver.app.core.MediaPlatform
import com.ytsaver.app.core.PlatformDetector
import com.ytsaver.app.data.model.AppIconOption
import com.ytsaver.app.data.model.AppearanceSettings
import com.ytsaver.app.data.model.DownloadRequestSpec
import com.ytsaver.app.data.model.DownloadTask
import com.ytsaver.app.data.model.HistoryItem
import com.ytsaver.app.data.model.MediaAnalysisResult
import com.ytsaver.app.data.model.MediaOutputType
import com.ytsaver.app.data.model.PlaylistEntry
import com.ytsaver.app.data.model.PreviewStreamInfo
import com.ytsaver.app.data.model.ScreenBackgroundKey
import com.ytsaver.app.data.model.ThemePreset
import com.ytsaver.app.data.model.UserSettings
import com.ytsaver.app.data.model.VideoCodecPreference
import com.ytsaver.app.data.model.VideoItemInfo
import com.ytsaver.app.data.model.VideoQualityOption
import com.ytsaver.app.engine.EngineState
import com.ytsaver.app.engine.OEmbedMetadata
import com.ytsaver.app.engine.StorageSaver
import com.ytsaver.app.engine.UpdateCheckResult
import com.ytsaver.app.service.DownloadForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

sealed class AnalysisUiState {
    data object Idle : AnalysisUiState()
    data class Loading(val url: String) : AnalysisUiState()
    data class SingleReady(
        val video: VideoItemInfo,
        val requestKey: String = video.url
    ) : AnalysisUiState()
    data class PlaylistReady(val playlist: MediaAnalysisResult.Playlist) : AnalysisUiState()
    data class Error(val error: FriendlyError) : AnalysisUiState()
}

sealed class PreviewUiState {
    data object Idle : PreviewUiState()
    data object Loading : PreviewUiState()
    data class Ready(
        val stream: PreviewStreamInfo,
        val frames: List<Bitmap> = emptyList()
    ) : PreviewUiState()
    data object Unavailable : PreviewUiState()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as YtSaverApplication
    private val httpClient = OkHttpClient()

    private var analyzeJob: Job? = null
    private var oEmbedPrefetchJob: Job? = null
    private var previewJob: Job? = null

    val appearance: StateFlow<AppearanceSettings> = app.appearanceFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppearanceSettings())

    val userSettings: StateFlow<UserSettings> = app.userSettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val engineState: StateFlow<EngineState> = app.youtubeDlEngine.state
    val queueTasks: StateFlow<List<DownloadTask>> = app.queueRepository.tasks
    val historyItems: StateFlow<List<HistoryItem>> = app.historyRepository.items

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _clipboardUrl = MutableStateFlow<String?>(null)
    val clipboardUrl: StateFlow<String?> = _clipboardUrl.asStateFlow()

    private val _oEmbedPreview = MutableStateFlow<OEmbedMetadata?>(null)
    val oEmbedPreview: StateFlow<OEmbedMetadata?> = _oEmbedPreview.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    private val _previewState = MutableStateFlow<PreviewUiState>(PreviewUiState.Idle)
    val previewState: StateFlow<PreviewUiState> = _previewState.asStateFlow()

    private val _uiMessage = MutableStateFlow<String?>(null)
    val uiMessage: StateFlow<String?> = _uiMessage.asStateFlow()

    private val _updateCheckResult = MutableStateFlow<UpdateCheckResult?>(null)
    val updateCheckResult: StateFlow<UpdateCheckResult?> = _updateCheckResult.asStateFlow()

    private val _isCheckingAppUpdate = MutableStateFlow(false)
    val isCheckingAppUpdate: StateFlow<Boolean> = _isCheckingAppUpdate.asStateFlow()

    fun setUrlInput(value: String) {
        _urlInput.value = value
        oEmbedPrefetchJob?.cancel()
        val extracted = PlatformDetector.extractFirstUrl(value)
        if (extracted == null || !PlatformDetector.isValidUrl(extracted)) {
            _oEmbedPreview.value = null
            return
        }
        val cached = app.oEmbedClient.getCached(extracted)
        if (cached != null) {
            _oEmbedPreview.value = cached
            return
        }
        oEmbedPrefetchJob = viewModelScope.launch {
            delay(150L)
            val meta = app.oEmbedClient.fetch(extracted)
            if (_urlInput.value.contains(extracted) || PlatformDetector.extractFirstUrl(_urlInput.value) == extracted) {
                _oEmbedPreview.value = meta
            }
        }
    }

    fun consumeUiMessage() {
        _uiMessage.value = null
    }

    fun dismissUpdateDialog() {
        _updateCheckResult.value = null
    }

    fun inspectClipboardText(rawClipboard: String?) {
        val detected = PlatformDetector.extractFirstUrl(rawClipboard)
        if (detected != null && detected != _urlInput.value.trim()) {
            _clipboardUrl.value = detected
        } else if (detected == null) {
            _clipboardUrl.value = null
        }
    }

    fun handleIncomingShare(sharedText: String?) {
        val extracted = PlatformDetector.extractFirstUrl(sharedText) ?: return
        _urlInput.value = extracted
        _clipboardUrl.value = null
        analyzeUrl(extracted)
    }

    fun analyzeUrl(rawUrl: String = _urlInput.value) {
        val extracted = PlatformDetector.extractFirstUrl(rawUrl) ?: rawUrl.trim()
        if (!PlatformDetector.isValidUrl(extracted)) {
            _uiMessage.value = app.getString(R.string.enter_valid_url)
            return
        }
        _urlInput.value = extracted
        analyzeJob?.cancel()
        previewJob?.cancel()
        _previewState.value = PreviewUiState.Idle

        val preferredCodec = userSettings.value.preferredCodec
        app.youtubeDlEngine.getCachedAnalysis(extracted, preferredCodec)?.let { cached ->
            _analysisState.value = when (cached) {
                is MediaAnalysisResult.SingleVideo -> AnalysisUiState.SingleReady(cached.video)
                is MediaAnalysisResult.Playlist -> AnalysisUiState.PlaylistReady(cached)
            }
            return
        }

        _analysisState.value = AnalysisUiState.Loading(extracted)

        analyzeJob = viewModelScope.launch {
            val ytDlpDeferred = async {
                app.youtubeDlEngine.analyzeUrl(
                    url = extracted,
                    preferredCodec = preferredCodec
                )
            }

            val looksLikeExplicitPlaylist = isExplicitPlaylistUrl(extracted)
            if (!looksLikeExplicitPlaylist) {
                launch {
                    val oembed = app.oEmbedClient.getCached(extracted)
                        ?: app.oEmbedClient.fetch(extracted)
                    if (oembed != null && ytDlpDeferred.isActive) {
                        _oEmbedPreview.value = oembed
                        val current = _analysisState.value
                        if (current is AnalysisUiState.Loading && current.url == extracted) {
                            _analysisState.value = AnalysisUiState.SingleReady(
                                video = VideoItemInfo(
                                    id = extracted.hashCode().toString(),
                                    url = extracted,
                                    title = oembed.title.ifBlank { oembed.platform.displayName },
                                    author = oembed.author,
                                    durationSeconds = 0L,
                                    thumbnailUrl = oembed.thumbnailUrl,
                                    platform = oembed.platform,
                                    qualityOptions = emptyList(),
                                    watermarkFreeOptions = emptyList(),
                                    bestAudioSizeBytes = 0L,
                                    subtitles = emptyList(),
                                    isMetadataLoading = true
                                ),
                                requestKey = extracted
                            )
                        }
                    }
                }
            }

            try {
                val result = ytDlpDeferred.await()
                _analysisState.value = when (result) {
                    is MediaAnalysisResult.SingleVideo -> AnalysisUiState.SingleReady(
                        video = result.video,
                        requestKey = extracted
                    )
                    is MediaAnalysisResult.Playlist -> AnalysisUiState.PlaylistReady(result)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                _analysisState.value = AnalysisUiState.Error(ErrorMapper.map(app, e))
            }
        }
    }

    private fun isExplicitPlaylistUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("/playlist?") ||
            lower.contains("/sets/") ||
            (lower.contains("list=") && !lower.contains("watch?v=") && !lower.contains("youtu.be/"))
    }

    fun clearAnalysis() {
        analyzeJob?.cancel()
        previewJob?.cancel()
        _analysisState.value = AnalysisUiState.Idle
        _previewState.value = PreviewUiState.Idle
    }

    fun loadPreview(video: VideoItemInfo, forceFallbackFetch: Boolean = false) {
        if (video.isMetadataLoading) return
        if (!forceFallbackFetch && (_previewState.value is PreviewUiState.Loading || _previewState.value is PreviewUiState.Ready)) {
            return
        }

        val cachedStream = if (!forceFallbackFetch) video.previewStream else null
        if (cachedStream != null) {
            _previewState.value = PreviewUiState.Ready(stream = cachedStream, frames = emptyList())
            previewJob?.cancel()
            previewJob = viewModelScope.launch {
                val frames = app.youtubeDlEngine.extractVideoThumbnails(
                    cachedStream,
                    video.durationSeconds,
                    count = 8
                )
                val current = _previewState.value
                if (current is PreviewUiState.Ready && current.stream.url == cachedStream.url && frames.isNotEmpty()) {
                    _previewState.value = current.copy(frames = frames)
                }
            }
            return
        }

        previewJob?.cancel()
        _previewState.value = PreviewUiState.Loading
        previewJob = viewModelScope.launch {
            val stream = app.youtubeDlEngine.getPreviewStreamUrl(video.url)
            if (stream == null) {
                _previewState.value = PreviewUiState.Unavailable
                return@launch
            }
            _previewState.value = PreviewUiState.Ready(stream = stream, frames = emptyList())
            val frames = app.youtubeDlEngine.extractVideoThumbnails(stream, video.durationSeconds, count = 8)
            val current = _previewState.value
            if (current is PreviewUiState.Ready && current.stream.url == stream.url && frames.isNotEmpty()) {
                _previewState.value = current.copy(frames = frames)
            }
        }
    }

    fun enqueueSingleDownload(
        video: VideoItemInfo,
        outputType: MediaOutputType,
        selectedQuality: VideoQualityOption?,
        tiktokNoWatermark: Boolean,
        isFragment: Boolean,
        fragmentStartSec: Long,
        fragmentEndSec: Long,
        preciseFragmentCut: Boolean,
        subtitleLang: String?,
        embedSubtitles: Boolean
    ) {
        val codecPref = userSettings.value.preferredCodec
        val qualityLabel = when (outputType) {
            MediaOutputType.AUDIO_M4A -> "M4A"
            MediaOutputType.AUDIO_MP3 -> "MP3 320k"
            MediaOutputType.VIDEO_MP4 -> selectedQuality?.label ?: app.getString(R.string.best_available)
        }

        val formatSelector = buildFormatSelector(
            outputType = outputType,
            selectedQuality = selectedQuality,
            platform = video.platform,
            tiktokNoWatermark = tiktokNoWatermark,
            codecPreference = codecPref
        )

        val fullSize = when (outputType) {
            MediaOutputType.AUDIO_M4A, MediaOutputType.AUDIO_MP3 -> video.bestAudioSizeBytes
            MediaOutputType.VIDEO_MP4 -> selectedQuality?.approxSizeBytes ?: 0L
        }
        val estimatedBytes = if (isFragment && fragmentEndSec > fragmentStartSec && video.durationSeconds > 0) {
            FormatUtils.estimateSectionBytes(
                fullBytes = fullSize,
                totalDurationSec = video.durationSeconds,
                sectionDurationSec = fragmentEndSec - fragmentStartSec
            )
        } else {
            fullSize
        }

        val spec = DownloadRequestSpec(
            sourceUrl = video.url,
            videoId = video.id,
            title = video.title,
            author = video.author.ifBlank { app.getString(R.string.unknown_author) },
            thumbnailUrl = video.thumbnailUrl,
            platform = video.platform,
            durationSeconds = video.durationSeconds,
            outputType = outputType,
            qualityLabel = qualityLabel,
            formatSelector = formatSelector,
            tiktokNoWatermark = tiktokNoWatermark,
            isFragment = isFragment,
            fragmentStartSec = fragmentStartSec,
            fragmentEndSec = fragmentEndSec,
            preciseFragmentCut = preciseFragmentCut,
            subtitleLang = subtitleLang,
            embedSubtitles = embedSubtitles,
            estimatedBytes = estimatedBytes,
            infoJsonPath = video.infoJsonPath
        )

        viewModelScope.launch {
            app.queueRepository.enqueue(listOf(DownloadTask(spec = spec)))
            DownloadForegroundService.sendAction(app, DownloadForegroundService.ACTION_START_SYNC)
            _uiMessage.value = app.getString(R.string.download_started)
        }
    }

    fun enqueuePlaylistDownloads(
        playlist: MediaAnalysisResult.Playlist,
        selectedEntries: List<PlaylistEntry>,
        outputType: MediaOutputType,
        maxHeight: Int? // null = best
    ) {
        if (selectedEntries.isEmpty()) return
        val codecPref = userSettings.value.preferredCodec
        val tasks = selectedEntries.map { entry ->
            val qualityLabel = when {
                outputType == MediaOutputType.AUDIO_M4A -> "M4A"
                outputType == MediaOutputType.AUDIO_MP3 -> "MP3 320k"
                maxHeight != null -> "${maxHeight}p"
                else -> app.getString(R.string.best_available)
            }
            val selector = when (outputType) {
                MediaOutputType.AUDIO_M4A -> "bestaudio[ext=m4a]/bestaudio[ext=mp4]/bestaudio/best"
                MediaOutputType.AUDIO_MP3 -> "bestaudio/best"
                MediaOutputType.VIDEO_MP4 -> buildGenericVideoSelector(maxHeight, codecPref)
            }
            DownloadTask(
                spec = DownloadRequestSpec(
                    sourceUrl = entry.url,
                    videoId = entry.id,
                    title = entry.title,
                    author = entry.author.ifBlank { playlist.author },
                    thumbnailUrl = entry.thumbnailUrl,
                    platform = playlist.platform,
                    durationSeconds = entry.durationSeconds,
                    outputType = outputType,
                    qualityLabel = qualityLabel,
                    formatSelector = selector
                )
            )
        }
        viewModelScope.launch {
            app.queueRepository.enqueue(tasks)
            DownloadForegroundService.sendAction(app, DownloadForegroundService.ACTION_START_SYNC)
            _uiMessage.value = app.getString(R.string.download_started)
        }
    }

    private fun buildFormatSelector(
        outputType: MediaOutputType,
        selectedQuality: VideoQualityOption?,
        platform: MediaPlatform,
        tiktokNoWatermark: Boolean,
        codecPreference: VideoCodecPreference
    ): String {
        if (outputType == MediaOutputType.AUDIO_M4A) {
            return "bestaudio[ext=m4a]/bestaudio[ext=mp4]/bestaudio/best"
        }
        if (outputType == MediaOutputType.AUDIO_MP3) {
            return "bestaudio/best"
        }
        if (selectedQuality != null) {
            return if (selectedQuality.isMuxed) {
                "${selectedQuality.formatId}/best[height<=${selectedQuality.height}]/best"
            } else {
                "${selectedQuality.formatId}+bestaudio[ext=m4a]/${selectedQuality.formatId}+bestaudio/bestvideo[height<=${selectedQuality.height}]+bestaudio/best"
            }
        }
        if (platform == MediaPlatform.TIKTOK && tiktokNoWatermark) {
            return "bv*[format_id!*='watermark']+ba/b[format_id!*='watermark']/b"
        }
        return buildGenericVideoSelector(null, codecPreference)
    }

    private fun buildGenericVideoSelector(maxHeight: Int?, codec: VideoCodecPreference): String {
        val hFilter = if (maxHeight != null) "[height<=$maxHeight]" else ""
        val codecHint = when (codec) {
            VideoCodecPreference.H264 -> "[vcodec^=avc]"
            VideoCodecPreference.VP9 -> "[vcodec^=vp9]"
            VideoCodecPreference.AV1 -> "[vcodec^=av01]"
            VideoCodecPreference.AUTO_GALLERY -> {
                if (maxHeight != null && maxHeight > 1080) "[vcodec^=vp9]" else "[vcodec^=avc]"
            }
        }
        return "bestvideo$hFilter$codecHint+bestaudio[ext=m4a]/bestvideo$hFilter+bestaudio/best$hFilter/best"
    }

    fun saveVideoThumbnail(video: VideoItemInfo) {
        val url = video.thumbnailUrl ?: run {
            _uiMessage.value = app.getString(R.string.thumbnail_save_failed)
            return
        }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder().url(url).build()
                    val tempFile = File(app.cacheDir, "thumb_${video.id}_${System.currentTimeMillis()}.jpg")
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val bytes = resp.body?.bytes() ?: error("Empty image")
                        tempFile.writeBytes(bytes)
                    }
                    val baseName = FormatUtils.sanitizeFileName("${video.title}_thumb")
                    app.storageSaver.saveFile(
                        sourceFile = tempFile,
                        desiredNameWithoutExt = baseName,
                        collection = StorageSaver.TargetCollection.PICTURES,
                        safTreeUri = userSettings.value.safTreeUri
                    )
                    tempFile.delete()
                }.isSuccess
            }
            _uiMessage.value = if (saved) {
                app.getString(R.string.thumbnail_saved)
            } else {
                app.getString(R.string.thumbnail_save_failed)
            }
        }
    }

    // Queue actions
    fun pauseTask(taskId: String) =
        DownloadForegroundService.sendAction(app, DownloadForegroundService.ACTION_PAUSE_TASK, taskId)

    fun resumeTask(taskId: String) =
        DownloadForegroundService.sendAction(app, DownloadForegroundService.ACTION_RESUME_TASK, taskId)

    fun cancelTask(taskId: String) =
        DownloadForegroundService.sendAction(app, DownloadForegroundService.ACTION_CANCEL_TASK, taskId)

    fun retryTask(taskId: String) =
        DownloadForegroundService.sendAction(app, DownloadForegroundService.ACTION_RETRY_TASK, taskId)

    fun removeTask(taskId: String) {
        viewModelScope.launch { app.queueRepository.removeTask(taskId) }
    }

    fun clearFinishedQueue() {
        viewModelScope.launch { app.queueRepository.clearFinished() }
    }

    // History actions
    fun removeHistoryItem(item: HistoryItem, deleteFile: Boolean) {
        viewModelScope.launch { app.historyRepository.removeItem(item, deleteFile) }
    }

    // Settings & Engine
    fun completeOnboarding() {
        viewModelScope.launch {
            app.preferencesRepository.updateUserSettings { it.copy(onboardingCompleted = true) }
        }
    }

    fun updateUserSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            app.preferencesRepository.updateUserSettings(transform)
            DownloadForegroundService.sendAction(app, DownloadForegroundService.ACTION_START_SYNC)
        }
    }

    fun setSafFolder(uri: Uri?, label: String?) {
        viewModelScope.launch {
            app.preferencesRepository.updateUserSettings {
                it.copy(safTreeUri = uri?.toString(), safFolderLabel = label)
            }
        }
    }

    fun updateEngineNow() {
        viewModelScope.launch {
            val res = app.youtubeDlEngine.updateEngine()
            res.onSuccess { status ->
                _uiMessage.value = when (status) {
                    YoutubeDL.UpdateStatus.DONE -> app.getString(R.string.engine_updated_done)
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE, null -> app.getString(R.string.engine_already_up_to_date)
                }
            }.onFailure { err ->
                _uiMessage.value = app.getString(R.string.engine_update_failed, err.message ?: "Error")
            }
        }
    }

    fun checkForAppUpdates() {
        if (_isCheckingAppUpdate.value) return
        _isCheckingAppUpdate.value = true
        viewModelScope.launch {
            val result = app.updateChecker.checkLatestRelease()
            _isCheckingAppUpdate.value = false
            _updateCheckResult.value = result
        }
    }

    // Appearance Customization
    fun applyThemePreset(preset: ThemePreset) {
        viewModelScope.launch { app.preferencesRepository.applyPreset(preset) }
    }

    fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
        viewModelScope.launch { app.preferencesRepository.updateAppearance(transform) }
    }

    fun setScreenBackground(screen: ScreenBackgroundKey, uri: Uri?) {
        viewModelScope.launch { app.preferencesRepository.setScreenBackground(screen, uri) }
    }

    fun setCustomLogo(uri: Uri?) {
        viewModelScope.launch { app.preferencesRepository.setCustomLogo(uri) }
    }

    fun setCustomHeader(uri: Uri?) {
        viewModelScope.launch { app.preferencesRepository.setCustomHeader(uri) }
    }

    fun setCustomButton(uri: Uri?) {
        viewModelScope.launch { app.preferencesRepository.setCustomButton(uri) }
    }

    fun importCustomFont(uri: Uri) {
        viewModelScope.launch {
            val ok = app.preferencesRepository.importCustomFont(uri)
            if (ok) _uiMessage.value = app.getString(R.string.custom_font_loaded)
        }
    }

    fun switchAppIcon(option: AppIconOption) {
        viewModelScope.launch {
            app.preferencesRepository.switchAppIcon(option)
            _uiMessage.value = app.getString(R.string.icon_changed_toast)
        }
    }

    suspend fun exportThemeJson(): String {
        return app.preferencesRepository.exportThemeJson(appearance.value)
    }

    fun importThemeJson(raw: String) {
        viewModelScope.launch {
            app.preferencesRepository.importThemeJson(raw)
                .onSuccess { _uiMessage.value = app.getString(R.string.theme_imported) }
                .onFailure { _uiMessage.value = app.getString(R.string.theme_import_error) }
        }
    }

    fun resetAppearance() {
        viewModelScope.launch {
            app.preferencesRepository.resetAppearanceToDefault()
            _uiMessage.value = app.getString(R.string.theme_reset_done)
        }
    }
}
