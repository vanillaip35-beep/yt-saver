package com.ytsaver.app.ui.screens

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.ytsaver.app.R
import com.ytsaver.app.core.FormatUtils
import com.ytsaver.app.core.MediaPlatform
import com.ytsaver.app.data.model.MediaOutputType
import com.ytsaver.app.data.model.ScreenBackgroundKey
import com.ytsaver.app.data.model.VideoItemInfo
import com.ytsaver.app.data.model.VideoQualityOption
import com.ytsaver.app.ui.components.HudButton
import com.ytsaver.app.ui.components.HudPanel
import com.ytsaver.app.ui.components.HudScreenBackdrop
import com.ytsaver.app.ui.components.PlatformBadge
import com.ytsaver.app.ui.theme.LocalAppearance
import com.ytsaver.app.ui.viewmodel.PreviewUiState
import kotlinx.coroutines.delay

@kotlin.OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun DetailQualityScreen(
    video: VideoItemInfo,
    requestKey: String,
    previewState: PreviewUiState,
    onBack: () -> Unit,
    onLoadPreview: () -> Unit,
    onReloadPreviewFallback: () -> Unit,
    onSaveThumbnail: () -> Unit,
    onDownload: (
        outputType: MediaOutputType,
        selectedQuality: VideoQualityOption?,
        tiktokNoWatermark: Boolean,
        isFragment: Boolean,
        startSec: Long,
        endSec: Long,
        preciseCut: Boolean,
        subtitleLang: String?,
        embedSubs: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val appearance = LocalAppearance.current
    val accent = Color(appearance.accentColorArgb)
    val glow = Color(appearance.glowColorArgb)
    val textColor = Color(appearance.textColorArgb)

    var outputType by remember(requestKey) { mutableStateOf(MediaOutputType.VIDEO_MP4) }
    var tiktokNoWatermark by remember(requestKey) { mutableStateOf(true) }

    val availableQualities = remember(video.id, video.qualityOptions, video.watermarkFreeOptions, tiktokNoWatermark) {
        if (video.platform == MediaPlatform.TIKTOK && tiktokNoWatermark && video.watermarkFreeOptions.isNotEmpty()) {
            video.watermarkFreeOptions
        } else {
            video.qualityOptions
        }
    }

    var selectedQuality by remember(requestKey, availableQualities) {
        mutableStateOf(
            availableQualities.lastOrNull { it.height <= 1080 } ?: availableQualities.lastOrNull()
        )
    }

    val maxDuration = video.durationSeconds.coerceAtLeast(1L)
    var isFragment by remember(requestKey) { mutableStateOf(false) }
    var preciseCut by remember(requestKey) { mutableStateOf(false) }
    var startSec by remember(requestKey) { mutableLongStateOf(0L) }
    var endSec by remember(requestKey) { mutableLongStateOf(maxDuration) }
    var startText by remember(requestKey) { mutableStateOf(FormatUtils.formatFullHms(0L)) }
    var endText by remember(requestKey) { mutableStateOf(FormatUtils.formatFullHms(maxDuration)) }
    var loopFragment by remember(requestKey) { mutableStateOf(true) }

    LaunchedEffect(video.durationSeconds) {
        if (video.durationSeconds > 1L) {
            if (endSec <= 1L || endSec > video.durationSeconds) {
                endSec = video.durationSeconds
                endText = FormatUtils.formatFullHms(video.durationSeconds)
            }
        }
    }

    LaunchedEffect(isFragment, video.isMetadataLoading, video.previewStream) {
        if (isFragment && !video.isMetadataLoading) {
            onLoadPreview()
        }
    }

    var selectedSubLang by remember(requestKey) { mutableStateOf<String?>(null) }
    var embedSubtitles by remember(requestKey) { mutableStateOf(true) }
    var subsMenuExpanded by remember { mutableStateOf(false) }
    var triedFallbackForStream by remember(requestKey) { mutableStateOf(false) }

    // ExoPlayer for preview when ready
    val exoPlayer = remember(previewState) {
        if (previewState is PreviewUiState.Ready) {
            val httpFactory = DefaultHttpDataSource.Factory().apply {
                setAllowCrossProtocolRedirects(true)
                if (previewState.stream.headers.isNotEmpty()) {
                    setDefaultRequestProperties(previewState.stream.headers)
                }
            }
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
                .build().apply {
                    addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            if (!triedFallbackForStream) {
                                triedFallbackForStream = true
                                onReloadPreviewFallback()
                            }
                        }
                    })
                    setMediaItem(MediaItem.fromUri(previewState.stream.url))
                    prepare()
                    playWhenReady = true
                }
        } else {
            null
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer?.release()
        }
    }

    // Loop preview within [startSec, endSec] when fragment mode is active
    LaunchedEffect(exoPlayer, isFragment, loopFragment, startSec, endSec) {
        if (exoPlayer != null && isFragment && loopFragment && endSec > startSec) {
            while (true) {
                delay(250L)
                if (exoPlayer.isPlaying) {
                    val pos = exoPlayer.currentPosition
                    val endMs = endSec * 1000L
                    val startMs = startSec * 1000L
                    if (pos >= endMs || pos < startMs - 1000L) {
                        exoPlayer.seekTo(startMs)
                    }
                }
            }
        }
    }

    val isAudioMode = outputType == MediaOutputType.AUDIO_M4A || outputType == MediaOutputType.AUDIO_MP3
    val fullSizeBytes = if (isAudioMode) {
        video.bestAudioSizeBytes
    } else {
        selectedQuality?.approxSizeBytes ?: 0L
    }
    val fragmentLen = (endSec - startSec).coerceAtLeast(1L)
    val estimatedSizeBytes = if (isFragment && video.durationSeconds > 0L) {
        FormatUtils.estimateSectionBytes(fullSizeBytes, video.durationSeconds, fragmentLen)
    } else {
        fullSizeBytes
    }

    HudScreenBackdrop(screenKey = ScreenBackgroundKey.DETAIL) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = accent
                    )
                }
                Text(
                    text = stringResource(R.string.media_details),
                    style = MaterialTheme.typography.titleLarge,
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
                PlatformBadge(platform = video.platform)
            }

            // Video info card (instant from oEmbed, enriched by yt-dlp)
            HudPanel(accentBorder = true, padding = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!video.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = video.thumbnailUrl,
                            contentDescription = video.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 112.dp, height = 68.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = textColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = video.author.ifBlank { stringResource(R.string.unknown_author) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (video.durationSeconds > 0L) {
                            Text(
                                text = FormatUtils.formatDuration(video.durationSeconds),
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                        }
                    }
                }
                if (!video.thumbnailUrl.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    HudButton(
                        text = stringResource(R.string.save_thumbnail),
                        icon = Icons.Rounded.Image,
                        isPrimary = false,
                        onClick = onSaveThumbnail,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Output Type: Video (MP4) vs Music (M4A default / MP3)
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = outputType == MediaOutputType.VIDEO_MP4,
                            onClick = { outputType = MediaOutputType.VIDEO_MP4 },
                            label = { Text(stringResource(R.string.format_video_mp4)) },
                            leadingIcon = { Icon(Icons.Rounded.Movie, null, Modifier.size(18.dp)) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.24f),
                                selectedLabelColor = accent
                            )
                        )
                        FilterChip(
                            selected = isAudioMode,
                            onClick = {
                                if (!isAudioMode) outputType = MediaOutputType.AUDIO_M4A
                            },
                            label = { Text(stringResource(R.string.format_music)) },
                            leadingIcon = { Icon(Icons.Rounded.MusicNote, null, Modifier.size(18.dp)) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.24f),
                                selectedLabelColor = accent
                            )
                        )
                    }

                    if (isAudioMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilterChip(
                                selected = outputType == MediaOutputType.AUDIO_M4A,
                                onClick = { outputType = MediaOutputType.AUDIO_M4A },
                                label = { Text(stringResource(R.string.format_music_m4a)) },
                                modifier = Modifier.weight(1f),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.20f),
                                    selectedLabelColor = accent
                                )
                            )
                            FilterChip(
                                selected = outputType == MediaOutputType.AUDIO_MP3,
                                onClick = { outputType = MediaOutputType.AUDIO_MP3 },
                                label = { Text(stringResource(R.string.format_music_mp3)) },
                                modifier = Modifier.weight(1f),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.20f),
                                    selectedLabelColor = accent
                                )
                            )
                        }
                    }
                }
            }

            // TikTok No Watermark option
            if (video.platform == MediaPlatform.TIKTOK && outputType == MediaOutputType.VIDEO_MP4) {
                HudPanel(padding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.tiktok_no_watermark),
                                style = MaterialTheme.typography.titleMedium,
                                color = textColor
                            )
                            Text(
                                text = stringResource(R.string.tiktok_no_watermark_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = textColor.copy(alpha = 0.7f)
                            )
                        }
                        Switch(
                            checked = tiktokNoWatermark,
                            onCheckedChange = { tiktokNoWatermark = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = accent, checkedTrackColor = accent.copy(alpha = 0.35f))
                        )
                    }
                }
            }

            // Quality selector (MP4) or Audio info card (with shimmer while yt-dlp finishes)
            HudPanel(padding = 12.dp) {
                if (video.isMetadataLoading) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.loading_formats),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                        ShimmerQualityGrid(accent = accent)
                    }
                } else if (isAudioMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (outputType == MediaOutputType.AUDIO_M4A) {
                                stringResource(R.string.m4a_best_quality_title)
                            } else {
                                stringResource(R.string.mp3_best_quality_title)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = accent
                        )
                        Text(
                            text = if (outputType == MediaOutputType.AUDIO_M4A) {
                                stringResource(R.string.m4a_best_quality_desc)
                            } else {
                                stringResource(R.string.mp3_best_quality_desc)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor.copy(alpha = 0.8f)
                        )
                        Text(
                            text = stringResource(R.string.estimated_size, FormatUtils.formatBytes(estimatedSizeBytes)),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.available_resolutions),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                        if (availableQualities.isEmpty()) {
                            Text(
                                text = stringResource(R.string.no_video_formats_found),
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor.copy(alpha = 0.8f)
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                availableQualities.forEach { option ->
                                    val isSelected = selectedQuality?.formatId == option.formatId &&
                                        selectedQuality?.height == option.height
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) accent.copy(alpha = 0.22f) else Color.Transparent,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) accent else accent.copy(alpha = 0.3f)
                                        ),
                                        modifier = Modifier.clickable { selectedQuality = option }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = option.label,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = if (isSelected) accent else textColor
                                            )
                                            Text(
                                                text = stringResource(R.string.codec_badge_format, option.codecLabel, option.fps),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = textColor.copy(alpha = 0.72f)
                                            )
                                            val approx = if (isFragment && video.durationSeconds > 0L) {
                                                FormatUtils.estimateSectionBytes(
                                                    option.approxSizeBytes,
                                                    video.durationSeconds,
                                                    fragmentLen
                                                )
                                            } else {
                                                option.approxSizeBytes
                                            }
                                            Text(
                                                text = FormatUtils.formatBytes(approx),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Subtitles (for MP4 when subtitles exist)
            if (!video.isMetadataLoading && outputType == MediaOutputType.VIDEO_MP4 && video.subtitles.isNotEmpty()) {
                HudPanel(padding = 12.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Subtitles, null, tint = accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.subtitles_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = accent
                            )
                        }

                        val selectedSubLabel = video.subtitles.firstOrNull { it.langCode == selectedSubLang }?.label
                            ?: stringResource(R.string.subtitles_none)

                        ExposedDropdownMenuBox(
                            expanded = subsMenuExpanded,
                            onExpandedChange = { subsMenuExpanded = !subsMenuExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedSubLabel,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subsMenuExpanded) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = accent.copy(alpha = 0.35f),
                                    focusedTextColor = textColor,
                                    unfocusedTextColor = textColor
                                )
                            )
                            ExposedDropdownMenu(
                                expanded = subsMenuExpanded,
                                onDismissRequest = { subsMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.subtitles_none)) },
                                    onClick = {
                                        selectedSubLang = null
                                        subsMenuExpanded = false
                                    }
                                )
                                video.subtitles.forEach { sub ->
                                    DropdownMenuItem(
                                        text = { Text("${sub.label} (${sub.langCode})") },
                                        onClick = {
                                            selectedSubLang = sub.langCode
                                            subsMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        if (selectedSubLang != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.subtitles_embed),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor
                                )
                                Switch(
                                    checked = embedSubtitles,
                                    onCheckedChange = { embedSubtitles = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = accent)
                                )
                            }
                        }
                    }
                }
            }

            // Full File vs Fragment Clipper + Media3 ExoPlayer Preview
            if (!video.isMetadataLoading && video.durationSeconds > 1L) {
                HudPanel(accentBorder = isFragment, padding = 12.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilterChip(
                                selected = !isFragment,
                                onClick = { isFragment = false },
                                label = { Text(stringResource(R.string.mode_full_file)) },
                                modifier = Modifier.weight(1f),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.24f),
                                    selectedLabelColor = accent
                                )
                            )
                            FilterChip(
                                selected = isFragment,
                                onClick = {
                                    isFragment = true
                                    onLoadPreview()
                                },
                                label = { Text(stringResource(R.string.mode_fragment)) },
                                leadingIcon = { Icon(Icons.Rounded.ContentCut, null, Modifier.size(16.dp)) },
                                modifier = Modifier.weight(1f),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = glow.copy(alpha = 0.28f),
                                    selectedLabelColor = glow
                                )
                            )
                        }

                        if (isFragment) {
                            // Preview Player (Media3 ExoPlayer)
                            Text(
                                text = stringResource(R.string.preview_player_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = accent
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black)
                                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                when (previewState) {
                                    PreviewUiState.Idle -> {
                                        HudButton(
                                            text = stringResource(R.string.load_preview),
                                            icon = Icons.Rounded.PlayArrow,
                                            onClick = onLoadPreview
                                        )
                                    }
                                    PreviewUiState.Loading -> {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(color = accent)
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = stringResource(R.string.loading_preview),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White
                                            )
                                        }
                                    }
                                    PreviewUiState.Unavailable -> {
                                        Text(
                                            text = stringResource(R.string.preview_unavailable),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.7f)
                                        )
                                    }
                                    is PreviewUiState.Ready -> {
                                        if (exoPlayer != null) {
                                            AndroidView(
                                                factory = { ctx ->
                                                    PlayerView(ctx).apply {
                                                        player = exoPlayer
                                                        useController = true
                                                        layoutParams = FrameLayout.LayoutParams(
                                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                                            ViewGroup.LayoutParams.MATCH_PARENT
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                            }

                            if (exoPlayer != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    FilterChip(
                                        selected = loopFragment,
                                        onClick = { loopFragment = !loopFragment },
                                        label = { Text(stringResource(R.string.loop_fragment)) },
                                        leadingIcon = { Icon(Icons.Rounded.Loop, null, Modifier.size(16.dp)) }
                                    )
                                    HudButton(
                                        text = stringResource(R.string.seek_to_start),
                                        icon = Icons.Rounded.SkipPrevious,
                                        isPrimary = false,
                                        onClick = {
                                            exoPlayer.seekTo(startSec * 1000L)
                                            exoPlayer.playWhenReady = true
                                        }
                                    )
                                }
                            }

                            // Optional filmstrip thumbnails bar above slider
                            if (previewState is PreviewUiState.Ready && previewState.frames.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                ) {
                                    previewState.frames.forEach { bmp ->
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                }
                            }

                            // Dual RangeSlider
                            RangeSlider(
                                value = startSec.toFloat()..endSec.toFloat(),
                                onValueChange = { range ->
                                    val newStart = range.start.toLong().coerceIn(0L, maxDuration - 1L)
                                    val newEnd = range.endInclusive.toLong().coerceIn(newStart + 1L, maxDuration)
                                    startSec = newStart
                                    endSec = newEnd
                                    startText = FormatUtils.formatFullHms(newStart)
                                    endText = FormatUtils.formatFullHms(newEnd)
                                    exoPlayer?.seekTo(newStart * 1000L)
                                },
                                valueRange = 0f..maxDuration.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = accent,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = accent.copy(alpha = 0.2f)
                                )
                            )

                            // HH:MM:SS text inputs
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = startText,
                                    onValueChange = { raw ->
                                        startText = raw
                                        FormatUtils.parseHmsToSeconds(raw)?.let { parsed ->
                                            if (parsed < endSec) {
                                                startSec = parsed.coerceIn(0L, maxDuration - 1L)
                                            }
                                        }
                                    },
                                    label = { Text(stringResource(R.string.start_time_label)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = accent,
                                        unfocusedBorderColor = accent.copy(alpha = 0.35f),
                                        focusedTextColor = textColor,
                                        unfocusedTextColor = textColor
                                    )
                                )
                                OutlinedTextField(
                                    value = endText,
                                    onValueChange = { raw ->
                                        endText = raw
                                        FormatUtils.parseHmsToSeconds(raw)?.let { parsed ->
                                            if (parsed > startSec) {
                                                endSec = parsed.coerceIn(startSec + 1L, maxDuration)
                                            }
                                        }
                                    },
                                    label = { Text(stringResource(R.string.end_time_label)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = accent,
                                        unfocusedBorderColor = accent.copy(alpha = 0.35f),
                                        focusedTextColor = textColor,
                                        unfocusedTextColor = textColor
                                    )
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.fragment_duration,
                                        FormatUtils.formatDuration(fragmentLen)
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent
                                )
                                Text(
                                    text = stringResource(
                                        R.string.estimated_size,
                                        FormatUtils.formatBytes(estimatedSizeBytes)
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = glow
                                )
                            }

                            // Precise cut toggle (default false = fast stream copy)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.precise_cut_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = textColor
                                    )
                                    Text(
                                        text = stringResource(R.string.precise_cut_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textColor.copy(alpha = 0.68f)
                                    )
                                }
                                Switch(
                                    checked = preciseCut,
                                    onCheckedChange = { preciseCut = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = accent,
                                        checkedTrackColor = accent.copy(alpha = 0.35f)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Download Action
            HudButton(
                text = if (video.isMetadataLoading) {
                    stringResource(R.string.loading_formats)
                } else {
                    stringResource(R.string.download)
                },
                icon = Icons.Rounded.Download,
                isPrimary = true,
                enabled = !video.isMetadataLoading,
                onClick = {
                    onDownload(
                        outputType,
                        selectedQuality,
                        tiktokNoWatermark,
                        isFragment,
                        startSec,
                        endSec,
                        preciseCut,
                        selectedSubLang,
                        embedSubtitles
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShimmerQualityGrid(accent: Color) {
    val transition = rememberInfiniteTransition(label = "quality_shimmer")
    val shift by transition.animateFloat(
        initialValue = -200f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            accent.copy(alpha = 0.08f),
            accent.copy(alpha = 0.24f),
            accent.copy(alpha = 0.08f)
        ),
        start = Offset(shift - 200f, 0f),
        end = Offset(shift, 120f)
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(4) {
            Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(brush)
            )
        }
    }
}
