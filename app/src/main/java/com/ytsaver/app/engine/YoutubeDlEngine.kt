package com.ytsaver.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.ytsaver.app.core.FormatUtils
import com.ytsaver.app.core.MediaPlatform
import com.ytsaver.app.core.PlatformDetector
import com.ytsaver.app.data.model.DownloadRequestSpec
import com.ytsaver.app.data.model.MediaAnalysisResult
import com.ytsaver.app.data.model.MediaOutputType
import com.ytsaver.app.data.model.PlaylistEntry
import com.ytsaver.app.data.model.PreviewStreamInfo
import com.ytsaver.app.data.model.SubtitleOption
import com.ytsaver.app.data.model.VideoCodecPreference
import com.ytsaver.app.data.model.VideoItemInfo
import com.ytsaver.app.data.model.VideoQualityOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class EngineState(
    val isReady: Boolean = false,
    val isInitializing: Boolean = true,
    val isUpdating: Boolean = false,
    val version: String = "",
    val initError: String? = null
)

class YoutubeDlEngine(private val appContext: Context) {

    private val initMutex = Mutex()
    private val _state = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private val speedRegex = Regex("""at\s+([0-9.]+\s*[KMGTP]?i?B/s)""", RegexOption.IGNORE_CASE)

    suspend fun ensureInitialized(): Boolean = initMutex.withLock {
        if (_state.value.isReady) return@withLock true
        _state.value = _state.value.copy(isInitializing = true, initError = null)
        return@withLock withContext(Dispatchers.IO) {
            try {
                YoutubeDL.getInstance().init(appContext)
                FFmpeg.getInstance().init(appContext)
                val ver = runCatching {
                    YoutubeDL.getInstance().version(appContext)
                        ?: YoutubeDL.getInstance().versionName(appContext)
                        ?: "bundled"
                }.getOrDefault("bundled")
                _state.value = _state.value.copy(
                    isReady = true,
                    isInitializing = false,
                    version = ver,
                    initError = null
                )
                true
            } catch (e: Throwable) {
                _state.value = _state.value.copy(
                    isReady = false,
                    isInitializing = false,
                    initError = e.message ?: "Init failed"
                )
                false
            }
        }
    }

    suspend fun updateEngine(
        channel: YoutubeDL.UpdateChannel = YoutubeDL.UpdateChannel.STABLE
    ): Result<YoutubeDL.UpdateStatus?> = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) {
            return@withContext Result.failure(IllegalStateException("Engine not initialized"))
        }
        _state.value = _state.value.copy(isUpdating = true)
        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(appContext, channel)
            val newVer = runCatching {
                YoutubeDL.getInstance().version(appContext)
                    ?: YoutubeDL.getInstance().versionName(appContext)
                    ?: _state.value.version
            }.getOrDefault(_state.value.version)
            _state.value = _state.value.copy(isUpdating = false, version = newVer)
            Result.success(status)
        } catch (e: Throwable) {
            _state.value = _state.value.copy(isUpdating = false)
            Result.failure(e)
        }
    }

    suspend fun analyzeUrl(
        url: String,
        preferredCodec: VideoCodecPreference
    ): MediaAnalysisResult = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) {
            throw YoutubeDLException(_state.value.initError ?: "Engine initialization failed")
        }

        val request = YoutubeDLRequest(url.trim()).apply {
            addOption("--dump-single-json")
            addOption("--flat-playlist")
            addOption("--no-warnings")
            addOption("--no-check-certificates")
        }

        val response = YoutubeDL.getInstance().execute(request, null, null)
        val jsonLine = response.out.trim()
            .lines()
            .lastOrNull { it.trim().startsWith("{") }
            ?: throw YoutubeDLException(response.err.ifBlank { "Empty metadata response" })

        val root = JSONObject(jsonLine)
        val type = root.optString("_type", "")
        val entriesArray = root.optJSONArray("entries")

        if (type == "playlist" && entriesArray != null && entriesArray.length() > 1) {
            val entries = parsePlaylistEntries(entriesArray, url)
            if (entries.isNotEmpty()) {
                val platform = PlatformDetector.detect(url, root.optString("extractor_key"))
                return@withContext MediaAnalysisResult.Playlist(
                    id = root.optString("id", url.hashCode().toString()),
                    title = root.optString("title", "Playlist"),
                    author = root.optString("uploader").ifBlank {
                        root.optString("channel", "Unknown")
                    },
                    platform = platform,
                    entries = entries
                )
            }
        }

        // Single video (or 1-item playlist wrapper)
        val videoJson = if (entriesArray != null && entriesArray.length() == 1) {
            val first = entriesArray.optJSONObject(0)
            if (first != null && first.has("formats")) {
                first
            } else {
                val entryUrl = first?.optString("url")?.ifBlank {
                    first.optString("webpage_url")
                } ?: url
                return@withContext analyzeSingleVideoExact(entryUrl, preferredCodec)
            }
        } else {
            root
        }

        MediaAnalysisResult.SingleVideo(parseSingleVideoJson(videoJson, url, preferredCodec))
    }

    private fun analyzeSingleVideoExact(
        url: String,
        preferredCodec: VideoCodecPreference
    ): MediaAnalysisResult.SingleVideo {
        val request = YoutubeDLRequest(url).apply {
            addOption("--dump-single-json")
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--no-check-certificates")
        }
        val response = YoutubeDL.getInstance().execute(request, null, null)
        val jsonLine = response.out.trim()
            .lines()
            .lastOrNull { it.trim().startsWith("{") }
            ?: throw YoutubeDLException(response.err.ifBlank { "Empty video metadata" })
        return MediaAnalysisResult.SingleVideo(
            parseSingleVideoJson(JSONObject(jsonLine), url, preferredCodec)
        )
    }

    private fun parsePlaylistEntries(array: JSONArray, fallbackBaseUrl: String): List<PlaylistEntry> {
        val list = ArrayList<PlaylistEntry>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id", "$i")
            val rawUrl = obj.optString("webpage_url").ifBlank { obj.optString("url") }
            val resolvedUrl = when {
                rawUrl.startsWith("http", ignoreCase = true) -> rawUrl
                fallbackBaseUrl.contains("youtube", true) || fallbackBaseUrl.contains("youtu.be", true) ->
                    "https://www.youtube.com/watch?v=$id"
                else -> fallbackBaseUrl
            }
            val thumb = obj.optString("thumbnail").ifBlank {
                extractBestThumbnail(obj.optJSONArray("thumbnails"))
            }
            list += PlaylistEntry(
                id = id,
                title = obj.optString("title", "Video #${i + 1}").ifBlank { "Video #${i + 1}" },
                url = resolvedUrl,
                author = obj.optString("uploader").ifBlank { obj.optString("channel", "") },
                durationSeconds = obj.optDouble("duration", 0.0).toLong().coerceAtLeast(0L),
                thumbnailUrl = thumb
            )
        }
        return list
    }

    private fun parseSingleVideoJson(
        root: JSONObject,
        fallbackUrl: String,
        preferredCodec: VideoCodecPreference
    ): VideoItemInfo {
        val webpageUrl = root.optString("webpage_url").ifBlank { fallbackUrl }
        val extractorKey = root.optString("extractor_key").ifBlank { root.optString("extractor") }
        val platform = PlatformDetector.detect(webpageUrl, extractorKey)
        val durationSec = root.optDouble("duration", 0.0).toLong().coerceAtLeast(0L)
        val title = root.optString("title")
            .ifBlank { root.optString("fulltitle") }
            .ifBlank { "Media_${root.optString("id", "file")}" }
        val author = root.optString("uploader")
            .ifBlank { root.optString("channel") }
            .ifBlank { root.optString("creator") }
            .ifBlank { root.optString("uploader_id") }
        val thumbnail = root.optString("thumbnail").ifBlank {
            extractBestThumbnail(root.optJSONArray("thumbnails"))
        }

        val formats = root.optJSONArray("formats") ?: JSONArray()
        val parsedFormats = parseRawFormats(formats, durationSec)

        // Best audio-only size for estimating muxed video+audio sizes
        val bestAudioSize = parsedFormats
            .filter { !it.hasVideo && it.hasAudio }
            .maxByOrNull { it.abr }
            ?.sizeBytes
            ?: estimateBytesFromBitrate(128.0, durationSec)

        val qualityAll = buildQualityOptions(
            rawFormats = parsedFormats,
            bestAudioSize = bestAudioSize,
            preferredCodec = preferredCodec,
            watermarkFreeOnly = false
        )
        val qualityNoWm = if (platform == MediaPlatform.TIKTOK) {
            buildQualityOptions(
                rawFormats = parsedFormats,
                bestAudioSize = bestAudioSize,
                preferredCodec = preferredCodec,
                watermarkFreeOnly = true
            )
        } else {
            emptyList()
        }

        val subtitles = parseSubtitles(root)

        return VideoItemInfo(
            id = root.optString("id", webpageUrl.hashCode().toString()),
            url = webpageUrl,
            title = title,
            author = author,
            durationSeconds = durationSec,
            thumbnailUrl = thumbnail,
            platform = platform,
            qualityOptions = qualityAll,
            watermarkFreeOptions = qualityNoWm,
            bestAudioSizeBytes = bestAudioSize,
            subtitles = subtitles
        )
    }

    private data class RawFormat(
        val formatId: String,
        val ext: String,
        val vcodec: String,
        val acodec: String,
        val width: Int,
        val height: Int,
        val fps: Int,
        val tbr: Double,
        val abr: Double,
        val formatNote: String,
        val sizeBytes: Long
    ) {
        val hasVideo: Boolean get() = vcodec != "none" && vcodec.isNotBlank() && height > 0
        val hasAudio: Boolean get() = acodec != "none" && acodec.isNotBlank()
        val isWatermarked: Boolean
            get() = formatId.contains("watermark", ignoreCase = true) ||
                formatNote.contains("watermark", ignoreCase = true)
    }

    private fun parseRawFormats(array: JSONArray, durationSec: Long): List<RawFormat> {
        val list = ArrayList<RawFormat>(array.length())
        for (i in 0 until array.length()) {
            val f = array.optJSONObject(i) ?: continue
            val formatId = f.optString("format_id")
            if (formatId.isBlank()) continue
            val ext = f.optString("ext")
            if (ext == "mhtml") continue
            val vcodec = f.optString("vcodec", "none")
            val acodec = f.optString("acodec", "none")
            val width = f.optInt("width", 0)
            val height = f.optInt("height", 0)
            val fps = f.optDouble("fps", 0.0).toInt()
            val tbr = f.optDouble("tbr", 0.0)
            val abr = f.optDouble("abr", 0.0)
            val note = f.optString("format_note")
            val exact = f.optLong("filesize", 0L)
            val approx = f.optLong("filesize_approx", 0L)
            val size = when {
                exact > 0L -> exact
                approx > 0L -> approx
                tbr > 0.0 && durationSec > 0L -> estimateBytesFromBitrate(tbr, durationSec)
                else -> 0L
            }
            list += RawFormat(
                formatId = formatId,
                ext = ext,
                vcodec = vcodec,
                acodec = acodec,
                width = width,
                height = height,
                fps = fps,
                tbr = tbr,
                abr = abr,
                formatNote = note,
                sizeBytes = size
            )
        }
        return list
    }

    private fun buildQualityOptions(
        rawFormats: List<RawFormat>,
        bestAudioSize: Long,
        preferredCodec: VideoCodecPreference,
        watermarkFreeOnly: Boolean
    ): List<VideoQualityOption> {
        val videoFormats = rawFormats.filter {
            it.hasVideo && (!watermarkFreeOnly || !it.isWatermarked)
        }
        if (videoFormats.isEmpty()) return emptyList()

        // Normalize resolution bucket by height (handles vertical videos where width < height nicely too)
        val grouped = videoFormats.groupBy { format ->
            val shortSide = if (format.width in 1 until format.height) format.width else format.height
            standardizeHeightBucket(shortSide)
        }

        return grouped.entries
            .sortedBy { it.key }
            .mapNotNull { (bucketHeight, candidates) ->
                val chosen = selectPreferredCandidate(candidates, bucketHeight, preferredCodec)
                    ?: return@mapNotNull null
                val totalApprox = if (chosen.hasAudio || chosen.sizeBytes == 0L) {
                    chosen.sizeBytes
                } else {
                    chosen.sizeBytes + bestAudioSize
                }
                val label = when {
                    bucketHeight >= 2160 -> "2160p 4K"
                    bucketHeight >= 1440 -> "1440p 2K"
                    else -> "${bucketHeight}p"
                }
                VideoQualityOption(
                    height = bucketHeight,
                    label = label,
                    formatId = chosen.formatId,
                    codecLabel = readableCodec(chosen.vcodec),
                    fps = chosen.fps.coerceAtLeast(30),
                    approxSizeBytes = totalApprox,
                    isMuxed = chosen.hasAudio,
                    isWatermarkFree = !chosen.isWatermarked
                )
            }
    }

    private fun standardizeHeightBucket(raw: Int): Int = when {
        raw <= 160 -> 144
        raw <= 280 -> 240
        raw <= 400 -> 360
        raw <= 540 -> 480
        raw <= 780 -> 720
        raw <= 1150 -> 1080
        raw <= 1550 -> 1440
        raw <= 2300 -> 2160
        else -> raw
    }

    private fun selectPreferredCandidate(
        candidates: List<RawFormat>,
        height: Int,
        pref: VideoCodecPreference
    ): RawFormat? {
        val targetCodec = when (pref) {
            VideoCodecPreference.AUTO_GALLERY -> if (height <= 1080) "h264" else "vp9"
            VideoCodecPreference.H264 -> "h264"
            VideoCodecPreference.VP9 -> "vp9"
            VideoCodecPreference.AV1 -> "av1"
        }

        val scored = candidates.sortedWith(
            compareByDescending<RawFormat> { matchesCodec(it.vcodec, targetCodec) }
                .thenByDescending { it.ext.equals("mp4", ignoreCase = true) }
                .thenByDescending { it.fps }
                .thenByDescending { it.tbr }
        )
        return scored.firstOrNull()
    }

    private fun matchesCodec(vcodec: String, target: String): Boolean {
        val lower = vcodec.lowercase()
        return when (target) {
            "h264" -> lower.contains("avc") || lower.contains("h264")
            "vp9" -> lower.contains("vp9") || lower.contains("vp09")
            "av1" -> lower.contains("av01") || lower.contains("av1")
            else -> false
        }
    }

    private fun readableCodec(vcodec: String): String {
        val lower = vcodec.lowercase()
        return when {
            lower.contains("avc") || lower.contains("h264") -> "H.264"
            lower.contains("vp9") || lower.contains("vp09") -> "VP9"
            lower.contains("av01") || lower.contains("av1") -> "AV1"
            lower.contains("hev") || lower.contains("hvc") || lower.contains("h265") -> "HEVC"
            else -> vcodec.substringBefore('.').uppercase(Locale.US).take(6)
        }
    }

    private fun parseSubtitles(root: JSONObject): List<SubtitleOption> {
        val result = LinkedHashMap<String, SubtitleOption>()
        val manual = root.optJSONObject("subtitles")
        manual?.keys()?.forEach { lang ->
            if (lang != "live_chat") {
                val arr = manual.optJSONArray(lang)
                val name = arr?.optJSONObject(0)?.optString("name").orEmpty()
                val display = name.ifBlank { Locale(lang).displayLanguage.ifBlank { lang } }
                result[lang] = SubtitleOption(langCode = lang, label = display, isAutoGenerated = false)
            }
        }
        val auto = root.optJSONObject("automatic_captions")
        auto?.keys()?.forEach { lang ->
            if (!result.containsKey(lang) && lang.length <= 8) {
                val display = Locale(lang).displayLanguage.ifBlank { lang }
                result[lang] = SubtitleOption(
                    langCode = lang,
                    label = "$display (Auto)",
                    isAutoGenerated = true
                )
            }
        }
        // Prioritize Ukrainian & English at the top
        return result.values.sortedWith(
            compareBy<SubtitleOption>(
                { it.langCode != "uk" && !it.langCode.startsWith("uk-") },
                { it.langCode != "en" && !it.langCode.startsWith("en-") },
                { it.isAutoGenerated },
                { it.label }
            )
        )
    }

    private fun extractBestThumbnail(array: JSONArray?): String? {
        if (array == null || array.length() == 0) return null
        var bestUrl: String? = null
        var bestScore = -1
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val url = item.optString("url")
            if (url.isBlank()) continue
            val score = item.optInt("width", 0) * item.optInt("height", 0)
            if (score >= bestScore) {
                bestScore = score
                bestUrl = url
            }
        }
        return bestUrl
    }

    private fun estimateBytesFromBitrate(kbps: Double, durationSec: Long): Long {
        if (kbps <= 0.0 || durationSec <= 0L) return 0L
        return ((kbps * 1000.0 / 8.0) * durationSec).toLong()
    }

    suspend fun getPreviewStreamUrl(url: String): PreviewStreamInfo? = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext null
        runCatching {
            val request = YoutubeDLRequest(url).apply {
                addOption("-f", "b[height<=720][vcodec!=none][acodec!=none]/b[vcodec!=none][acodec!=none]/b")
                addOption("--dump-single-json")
                addOption("--no-playlist")
                addOption("--no-warnings")
            }
            val response = YoutubeDL.getInstance().execute(request, null, null)
            val jsonLine = response.out.trim().lines().lastOrNull { it.trim().startsWith("{") }
            if (jsonLine != null) {
                val obj = JSONObject(jsonLine)
                val streamUrl = obj.optString("url")
                if (streamUrl.startsWith("http")) {
                    val headers = mutableMapOf<String, String>()
                    obj.optJSONObject("http_headers")?.let { hdrObj ->
                        hdrObj.keys().forEach { k ->
                            headers[k] = hdrObj.optString(k)
                        }
                    }
                    return@runCatching PreviewStreamInfo(streamUrl, headers)
                }
            }
            // Fallback to direct -g
            val fallbackReq = YoutubeDLRequest(url).apply {
                addOption("-f", "b[height<=720][vcodec!=none][acodec!=none]/b")
                addOption("-g")
                addOption("--no-playlist")
                addOption("--no-warnings")
            }
            val direct = YoutubeDL.getInstance().execute(fallbackReq, null, null).out
                .lines().firstOrNull { it.startsWith("http") }
            direct?.let { PreviewStreamInfo(it) }
        }.getOrNull()
    }

    suspend fun extractVideoThumbnails(
        preview: PreviewStreamInfo,
        durationSeconds: Long,
        count: Int = 8
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (durationSeconds <= 1L) return@withContext emptyList()
        withTimeoutOrNull(8000L) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(preview.url, preview.headers)
                    val bitmaps = ArrayList<Bitmap>(count)
                    val stepUs = (durationSeconds * 1_000_000L) / (count + 1)
                    for (i in 1..count) {
                        val timeUs = stepUs * i
                        val frame = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                timeUs,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                160,
                                90
                            )
                        } else {
                            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?.let { Bitmap.createScaledBitmap(it, 160, 90, true) }
                        }
                        if (frame != null) bitmaps += frame
                    }
                    bitmaps
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrDefault(emptyList())
        } ?: emptyList()
    }

    fun executeDownload(
        taskId: String,
        spec: DownloadRequestSpec,
        outputDir: File,
        tempDir: File,
        baseFileName: String,
        onProgress: (progress: Float, etaSeconds: Long, speed: String, isProcessing: Boolean) -> Unit
    ): List<File> {
        outputDir.mkdirs()
        tempDir.mkdirs()

        val request = YoutubeDLRequest(spec.sourceUrl).apply {
            addOption("--no-mtime")
            addOption("--no-playlist")
            addOption("--continue")
            addOption("--newline")
            addOption("--no-warnings")
            addOption("--no-check-certificates")
            addOption("-P", "temp:${tempDir.absolutePath}")
            addOption("-o", "${outputDir.absolutePath}/$baseFileName.%(ext)s")

            if (spec.outputType == MediaOutputType.AUDIO_MP3) {
                addOption("-x")
                addOption("--audio-format", "mp3")
                addOption("--audio-quality", "0")
                addOption("--embed-thumbnail")
                addOption("--add-metadata")
            } else {
                addOption("-f", spec.formatSelector)
                addOption("--merge-output-format", "mp4")
                addOption("--add-metadata")
                if (!spec.subtitleLang.isNullOrBlank()) {
                    addOption("--write-subs")
                    addOption("--write-auto-subs")
                    addOption("--sub-langs", spec.subtitleLang)
                    if (spec.embedSubtitles) {
                        addOption("--embed-subs")
                    } else {
                        addOption("--convert-subs", "srt")
                    }
                }
            }

            if (spec.isFragment && spec.fragmentEndSec > spec.fragmentStartSec) {
                val startStr = FormatUtils.formatFullHms(spec.fragmentStartSec)
                val endStr = FormatUtils.formatFullHms(spec.fragmentEndSec)
                addOption("--download-sections", "*$startStr-$endStr")
                addOption("--force-keyframes-at-cuts")
            }
        }

        YoutubeDL.getInstance().execute(request, taskId) { progress, etaInSeconds, line ->
            val speed = speedRegex.find(line)?.groupValues?.getOrNull(1).orEmpty()
            val isProcessing = line.contains("[Merger]", true) ||
                line.contains("[ExtractAudio]", true) ||
                line.contains("[ffmpeg]", true) ||
                line.contains("[EmbedThumbnail]", true) ||
                line.contains("[Metadata]", true)
            onProgress(progress.coerceIn(0f, 100f), etaInSeconds, speed, isProcessing)
        }

        return outputDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.length() }
            ?: emptyList()
    }

    fun cancelProcess(taskId: String): Boolean {
        return runCatching { YoutubeDL.getInstance().destroyProcessById(taskId) }.getOrDefault(false)
    }
}
