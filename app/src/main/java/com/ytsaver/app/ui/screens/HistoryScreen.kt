package com.ytsaver.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.ytsaver.app.R
import com.ytsaver.app.core.FormatUtils
import com.ytsaver.app.data.model.HistoryItem
import com.ytsaver.app.data.model.ScreenBackgroundKey
import com.ytsaver.app.ui.components.HudPanel
import com.ytsaver.app.ui.components.HudScreenBackdrop
import com.ytsaver.app.ui.components.PlatformBadge
import com.ytsaver.app.ui.theme.LocalAppearance
import java.io.File

@Composable
fun HistoryScreen(
    items: List<HistoryItem>,
    onDeleteItem: (HistoryItem, Boolean) -> Unit
) {
    val context = LocalContext.current
    val appearance = LocalAppearance.current
    val accent = Color(appearance.accentColorArgb)
    val textColor = Color(appearance.textColorArgb)

    var searchQuery by remember { mutableStateOf("") }
    var itemPendingDelete by remember { mutableStateOf<HistoryItem?>(null) }

    val filtered = remember(items, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) items
        else items.filter {
            it.title.lowercase().contains(q) ||
                it.author.lowercase().contains(q) ||
                it.platform.displayName.lowercase().contains(q) ||
                it.qualityLabel.lowercase().contains(q)
        }
    }

    fun resolveViewUri(item: HistoryItem): Uri? {
        val parsed = runCatching { Uri.parse(item.fileUri) }.getOrNull() ?: return null
        return if (parsed.scheme == "file") {
            val file = parsed.path?.let { File(it) } ?: return null
            if (!file.exists()) return null
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else {
            parsed
        }
    }

    fun openItem(item: HistoryItem) {
        val uri = resolveViewUri(item)
        if (uri == null) {
            Toast.makeText(context, context.getString(R.string.file_open_error), Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, item.title))
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.file_open_error), Toast.LENGTH_SHORT).show()
        }
    }

    fun shareItem(item: HistoryItem) {
        val uri = resolveViewUri(item)
        if (uri == null) {
            Toast.makeText(context, context.getString(R.string.file_open_error), Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, item.title))
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.file_open_error), Toast.LENGTH_SHORT).show()
        }
    }

    HudScreenBackdrop(screenKey = ScreenBackgroundKey.HISTORY) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineMedium,
                color = textColor
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        text = stringResource(R.string.history_search_hint),
                        color = textColor.copy(alpha = 0.45f)
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = accent) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Clear, stringResource(R.string.clear), tint = textColor.copy(alpha = 0.7f))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(appearance.cornerRadiusDp.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = accent.copy(alpha = 0.35f),
                    focusedTextColor = textColor,
                    unfocusedTextColor = textColor
                )
            )

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    HudPanel(padding = 24.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = accent.copy(alpha = 0.7f),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.history_empty),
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
                    items(filtered, key = { it.id }) { item ->
                        HudPanel(padding = 12.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!item.thumbnailUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = item.thumbnailUrl,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 76.dp, height = 48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = textColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.author,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = textColor.copy(alpha = 0.7f),
                                            maxLines = 1
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            PlatformBadge(platform = item.platform)
                                            Text(
                                                text = "${item.qualityLabel} • ${FormatUtils.formatBytes(item.fileSizeBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accent
                                            )
                                        }
                                        if (item.isFragment && !item.fragmentRange.isNullOrBlank()) {
                                            Text(
                                                text = "✂ ${item.fragmentRange}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(appearance.glowColorArgb)
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(onClick = { openItem(item) }) {
                                        Icon(Icons.Rounded.OpenInNew, stringResource(R.string.open), tint = accent)
                                    }
                                    IconButton(onClick = { shareItem(item) }) {
                                        Icon(Icons.Rounded.Share, stringResource(R.string.share), tint = accent)
                                    }
                                    IconButton(onClick = { itemPendingDelete = item }) {
                                        Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    itemPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemPendingDelete = null },
            title = { Text(stringResource(R.string.history_delete_confirm_title)) },
            text = { Text(stringResource(R.string.history_delete_confirm_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteItem(target, true)
                        itemPendingDelete = null
                    }
                ) {
                    Text(stringResource(R.string.delete_with_file), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { itemPendingDelete = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                    TextButton(
                        onClick = {
                            onDeleteItem(target, false)
                            itemPendingDelete = null
                        }
                    ) {
                        Text(stringResource(R.string.delete_entry_only))
                    }
                }
            }
        )
    }
}
