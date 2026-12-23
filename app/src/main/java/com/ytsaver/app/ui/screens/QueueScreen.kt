package com.ytsaver.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.ytsaver.app.data.model.DownloadStatus
import com.ytsaver.app.data.model.DownloadTask
import com.ytsaver.app.data.model.ScreenBackgroundKey
import com.ytsaver.app.ui.components.HudPanel
import com.ytsaver.app.ui.components.HudScreenBackdrop
import com.ytsaver.app.ui.components.PlatformBadge
import com.ytsaver.app.ui.theme.LocalAppearance

@Composable
fun QueueScreen(
    tasks: List<DownloadTask>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearFinished: () -> Unit
) {
    val appearance = LocalAppearance.current
    val accent = Color(appearance.accentColorArgb)
    val textColor = Color(appearance.textColorArgb)

    HudScreenBackdrop(screenKey = ScreenBackgroundKey.QUEUE) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.queue_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = textColor
                )
                if (tasks.any { it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.CANCELED }) {
                    TextButton(onClick = onClearFinished) {
                        Icon(Icons.Rounded.DeleteSweep, null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.clear_completed), color = accent)
                    }
                }
            }

            if (tasks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    HudPanel(padding = 24.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = accent.copy(alpha = 0.7f),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.queue_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor.copy(alpha = 0.75f)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(tasks, key = { it.id }) { task ->
                        QueueTaskCard(
                            task = task,
                            accent = accent,
                            textColor = textColor,
                            onPause = { onPause(task.id) },
                            onResume = { onResume(task.id) },
                            onCancel = { onCancel(task.id) },
                            onRetry = { onRetry(task.id) },
                            onRemove = { onRemove(task.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueTaskCard(
    task: DownloadTask,
    accent: Color,
    textColor: Color,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit
) {
    val stageText = when (task.stage) {
        com.ytsaver.app.data.model.DownloadStage.PREPARING -> stringResource(R.string.stage_preparing)
        com.ytsaver.app.data.model.DownloadStage.FETCHING_INFO -> stringResource(R.string.stage_fetching_info)
        com.ytsaver.app.data.model.DownloadStage.CUTTING_FRAGMENT -> stringResource(R.string.stage_cutting_fragment)
        com.ytsaver.app.data.model.DownloadStage.MERGING_FFMPEG -> stringResource(R.string.status_processing)
        com.ytsaver.app.data.model.DownloadStage.EXTRACTING_AUDIO -> stringResource(R.string.stage_extracting_audio)
        com.ytsaver.app.data.model.DownloadStage.EMBEDDING_METADATA -> stringResource(R.string.stage_embedding_metadata)
        com.ytsaver.app.data.model.DownloadStage.DOWNLOADING -> stringResource(R.string.status_downloading)
    }

    val statusText = when (task.status) {
        DownloadStatus.QUEUED -> stringResource(R.string.status_queued)
        DownloadStatus.WAITING_WIFI -> stringResource(R.string.status_waiting_wifi)
        DownloadStatus.DOWNLOADING, DownloadStatus.PROCESSING -> stageText
        DownloadStatus.PAUSED -> stringResource(R.string.status_paused)
        DownloadStatus.COMPLETED -> stringResource(R.string.status_completed)
        DownloadStatus.FAILED -> stringResource(R.string.status_failed)
        DownloadStatus.CANCELED -> stringResource(R.string.status_canceled)
    }

    val isActive = task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PROCESSING
    val isIndeterminate = task.status == DownloadStatus.PROCESSING || task.progressPercent < 0f

    HudPanel(accentBorder = isActive, padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!task.spec.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = task.spec.thumbnailUrl,
                        contentDescription = task.spec.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 72.dp, height = 46.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.spec.title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlatformBadge(platform = task.spec.platform)
                        Text(
                            text = task.spec.qualityLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                        if (task.spec.isFragment) {
                            Text(
                                text = "✂",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                        }
                    }
                }
            }

            if (isActive || task.status == DownloadStatus.PAUSED) {
                if (isIndeterminate) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.16f)
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { (task.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.16f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val metricLine = buildString {
                    append(statusText)
                    if (isActive) {
                        if (task.progressPercent >= 0f && task.status == DownloadStatus.DOWNLOADING) {
                            append(" • ${task.progressPercent.toInt()}%")
                        }
                        if (task.statusDetail.isNotBlank()) append(" • ${task.statusDetail}")
                        if (task.speedText.isNotBlank()) append(" • ${task.speedText}")
                        if (task.etaSeconds > 0 && task.progressPercent >= 0f) {
                            append(" • ${FormatUtils.formatDuration(task.etaSeconds)}")
                        }
                    }
                }
                Text(
                    text = metricLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.status == DownloadStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        textColor.copy(alpha = 0.8f)
                    },
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (task.status) {
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.WAITING_WIFI -> {
                            IconButton(onClick = onPause) {
                                Icon(Icons.Rounded.Pause, stringResource(R.string.pause), tint = accent)
                            }
                            IconButton(onClick = onCancel) {
                                Icon(Icons.Rounded.Cancel, stringResource(R.string.cancel), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        DownloadStatus.PAUSED -> {
                            IconButton(onClick = onResume) {
                                Icon(Icons.Rounded.PlayArrow, stringResource(R.string.resume), tint = accent)
                            }
                            IconButton(onClick = onCancel) {
                                Icon(Icons.Rounded.Cancel, stringResource(R.string.cancel), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                            IconButton(onClick = onRetry) {
                                Icon(Icons.Rounded.Refresh, stringResource(R.string.retry), tint = accent)
                            }
                            IconButton(onClick = onRemove) {
                                Icon(Icons.Rounded.Cancel, stringResource(R.string.delete), tint = textColor.copy(alpha = 0.6f))
                            }
                        }
                        DownloadStatus.COMPLETED, DownloadStatus.PROCESSING -> {
                            if (task.status == DownloadStatus.COMPLETED) {
                                IconButton(onClick = onRemove) {
                                    Icon(Icons.Rounded.Cancel, stringResource(R.string.delete), tint = textColor.copy(alpha = 0.6f))
                                }
                            }
                        }
                    }
                }
            }

            if (!task.errorMessage.isNullOrBlank()) {
                Text(
                    text = task.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
