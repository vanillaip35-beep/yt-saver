package com.ytsaver.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ytsaver.app.R
import com.ytsaver.app.core.FormatUtils
import com.ytsaver.app.data.model.MediaAnalysisResult
import com.ytsaver.app.data.model.MediaOutputType
import com.ytsaver.app.data.model.PlaylistEntry
import com.ytsaver.app.data.model.ScreenBackgroundKey
import com.ytsaver.app.ui.components.HudButton
import com.ytsaver.app.ui.components.HudPanel
import com.ytsaver.app.ui.components.HudScreenBackdrop
import com.ytsaver.app.ui.components.PlatformBadge
import com.ytsaver.app.ui.theme.LocalAppearance

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaylistScreen(
    playlist: MediaAnalysisResult.Playlist,
    onBack: () -> Unit,
    onDownloadSelected: (List<PlaylistEntry>, MediaOutputType, Int?) -> Unit
) {
    val appearance = LocalAppearance.current
    val accent = Color(appearance.accentColorArgb)
    val textColor = Color(appearance.textColorArgb)

    val selectedIds = remember(playlist.id) {
        mutableStateMapOf<String, Boolean>().apply {
            playlist.entries.forEach { put(it.id, true) }
        }
    }
    var outputType by remember { mutableStateOf(MediaOutputType.VIDEO_MP4) }
    var maxHeight by remember { mutableStateOf<Int?>(1080) }

    val selectedCount = playlist.entries.count { selectedIds[it.id] == true }

    HudScreenBackdrop(screenKey = ScreenBackgroundKey.DETAIL) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.playlist_count, playlist.entries.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
                PlatformBadge(platform = playlist.platform)
            }

            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val isAudio = outputType == MediaOutputType.AUDIO_M4A || outputType == MediaOutputType.AUDIO_MP3
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = outputType == MediaOutputType.VIDEO_MP4,
                            onClick = { outputType = MediaOutputType.VIDEO_MP4 },
                            label = { Text(stringResource(R.string.format_video_mp4)) },
                            leadingIcon = { Icon(Icons.Rounded.Movie, null, Modifier.size(16.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.25f),
                                selectedLabelColor = accent
                            )
                        )
                        FilterChip(
                            selected = isAudio,
                            onClick = {
                                if (!isAudio) outputType = MediaOutputType.AUDIO_M4A
                            },
                            label = { Text(stringResource(R.string.format_music)) },
                            leadingIcon = { Icon(Icons.Rounded.MusicNote, null, Modifier.size(16.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.25f),
                                selectedLabelColor = accent
                            )
                        )
                    }

                    if (isAudio) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = outputType == MediaOutputType.AUDIO_M4A,
                                onClick = { outputType = MediaOutputType.AUDIO_M4A },
                                label = { Text(stringResource(R.string.format_music_m4a)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.22f),
                                    selectedLabelColor = accent
                                )
                            )
                            FilterChip(
                                selected = outputType == MediaOutputType.AUDIO_MP3,
                                onClick = { outputType = MediaOutputType.AUDIO_MP3 },
                                label = { Text(stringResource(R.string.format_music_mp3)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.22f),
                                    selectedLabelColor = accent
                                )
                            )
                        }
                    }

                    if (outputType == MediaOutputType.VIDEO_MP4) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(null to stringResource(R.string.best_available), 2160 to "4K", 1080 to "1080p", 720 to "720p", 480 to "480p").forEach { (h, label) ->
                                FilterChip(
                                    selected = maxHeight == h,
                                    onClick = { maxHeight = h },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.22f),
                                        selectedLabelColor = accent
                                    )
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = { playlist.entries.forEach { selectedIds[it.id] = true } }) {
                            Icon(Icons.Rounded.CheckBox, null, Modifier.size(16.dp), tint = accent)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.select_all), color = accent)
                        }
                        TextButton(onClick = { playlist.entries.forEach { selectedIds[it.id] = false } }) {
                            Icon(Icons.Rounded.CheckBoxOutlineBlank, null, Modifier.size(16.dp), tint = textColor)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.deselect_all), color = textColor)
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(playlist.entries, key = { it.id }) { entry ->
                    val checked = selectedIds[entry.id] == true
                    HudPanel(
                        padding = 10.dp,
                        accentBorder = checked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedIds[entry.id] = !checked }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { selectedIds[entry.id] = it },
                                colors = CheckboxDefaults.colors(checkedColor = accent)
                            )
                            if (!entry.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = entry.thumbnailUrl,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 72.dp, height = 44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (entry.durationSeconds > 0L) {
                                    Text(
                                        text = FormatUtils.formatDuration(entry.durationSeconds),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HudButton(
                text = stringResource(R.string.download_selected, selectedCount),
                icon = Icons.Rounded.Download,
                enabled = selectedCount > 0,
                onClick = {
                    val chosen = playlist.entries.filter { selectedIds[it.id] == true }
                    onDownloadSelected(chosen, outputType, maxHeight)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
