package com.ytsaver.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.ytsaver.app.R
import com.ytsaver.app.core.AppConfig
import com.ytsaver.app.data.model.ScreenBackgroundKey
import com.ytsaver.app.data.model.UserSettings
import com.ytsaver.app.data.model.VideoCodecPreference
import com.ytsaver.app.engine.EngineState
import com.ytsaver.app.engine.UpdateCheckResult
import com.ytsaver.app.ui.components.HudButton
import com.ytsaver.app.ui.components.HudPanel
import com.ytsaver.app.ui.components.HudScreenBackdrop
import com.ytsaver.app.ui.theme.LocalAppearance
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    engineState: EngineState,
    isCheckingUpdate: Boolean,
    updateCheckResult: UpdateCheckResult?,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onSetSafFolder: (Uri?, String?) -> Unit,
    onUpdateEngineNow: () -> Unit,
    onCheckAppUpdates: () -> Unit,
    onDismissUpdateDialog: () -> Unit
) {
    val context = LocalContext.current
    val appearance = LocalAppearance.current
    val accent = Color(appearance.accentColorArgb)
    val textColor = Color(appearance.textColorArgb)

    var templateDraft by remember(settings.filenameTemplate) { mutableStateOf(settings.filenameTemplate) }

    val safLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            val label = DocumentFile.fromTreeUri(context, uri)?.name ?: uri.lastPathSegment
            onSetSafFolder(uri, label)
        }
    }

    HudScreenBackdrop(screenKey = ScreenBackgroundKey.SETTINGS) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = textColor
            )

            // Storage & Filename Template
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Folder, null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.storage_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                    }
                    Text(
                        text = stringResource(R.string.save_location) + ": " +
                            if (settings.safTreeUri != null) {
                                settings.safFolderLabel ?: stringResource(R.string.location_saf)
                            } else {
                                stringResource(R.string.location_gallery)
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HudButton(
                            text = stringResource(R.string.choose_folder),
                            icon = Icons.Rounded.Folder,
                            isPrimary = false,
                            onClick = { safLauncher.launch(null) },
                            modifier = Modifier.weight(1f)
                        )
                        if (settings.safTreeUri != null) {
                            HudButton(
                                text = stringResource(R.string.reset_to_gallery),
                                isPrimary = false,
                                onClick = { onSetSafFolder(null, null) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = templateDraft,
                        onValueChange = {
                            templateDraft = it
                            onUpdateSettings { s -> s.copy(filenameTemplate = it.ifBlank { "{title}" }) }
                        },
                        label = { Text(stringResource(R.string.filename_template)) },
                        supportingText = {
                            Text(
                                text = stringResource(R.string.template_tokens_hint),
                                color = textColor.copy(alpha = 0.65f)
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = accent.copy(alpha = 0.35f),
                            focusedTextColor = textColor,
                            unfocusedTextColor = textColor
                        )
                    )
                }
            }

            // Engine, Codec & Queue
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.downloads_section),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                    Text(
                        text = stringResource(R.string.preferred_codec),
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            VideoCodecPreference.AUTO_GALLERY to stringResource(R.string.codec_auto_gallery),
                            VideoCodecPreference.H264 to stringResource(R.string.codec_h264),
                            VideoCodecPreference.VP9 to stringResource(R.string.codec_vp9),
                            VideoCodecPreference.AV1 to stringResource(R.string.codec_av1)
                        ).forEach { (codec, label) ->
                            FilterChip(
                                selected = settings.preferredCodec == codec,
                                onClick = { onUpdateSettings { it.copy(preferredCodec = codec) } },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.24f),
                                    selectedLabelColor = accent
                                )
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.max_concurrent, settings.maxConcurrentDownloads),
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor
                    )
                    Slider(
                        value = settings.maxConcurrentDownloads.toFloat(),
                        onValueChange = { v ->
                            onUpdateSettings { it.copy(maxConcurrentDownloads = v.roundToInt().coerceIn(1, 4)) }
                        },
                        valueRange = 1f..4f,
                        steps = 2,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = accent.copy(alpha = 0.2f)
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Wifi, null, tint = accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.wifi_only),
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor
                            )
                        }
                        Switch(
                            checked = settings.wifiOnly,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(wifiOnly = c) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = accent)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.auto_update_engine),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = settings.autoUpdateYtDlp,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(autoUpdateYtDlp = c) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = accent)
                        )
                    }

                    Text(
                        text = stringResource(
                            R.string.engine_version_label,
                            engineState.version.ifBlank { "…" }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                    HudButton(
                        text = if (engineState.isUpdating) {
                            stringResource(R.string.engine_updating)
                        } else {
                            stringResource(R.string.update_engine_btn)
                        },
                        icon = Icons.Rounded.Sync,
                        isPrimary = false,
                        enabled = !engineState.isUpdating && !engineState.isInitializing,
                        onClick = onUpdateEngineNow,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Updates & About
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.updates_about_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                    }

                    HudButton(
                        text = if (isCheckingUpdate) {
                            stringResource(R.string.checking_updates)
                        } else {
                            stringResource(R.string.check_app_updates)
                        },
                        icon = Icons.Rounded.SystemUpdate,
                        isPrimary = true,
                        enabled = !isCheckingUpdate,
                        onClick = onCheckAppUpdates,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "${AppConfig.APP_NAME} — ${stringResource(R.string.app_version_text, AppConfig.VERSION_NAME)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = textColor
                    )

                    HudButton(
                        text = stringResource(R.string.github_repo_btn),
                        icon = Icons.Rounded.OpenInNew,
                        isPrimary = false,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(AppConfig.githubRepoUrl))
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = stringResource(R.string.legal_disclaimer),
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor.copy(alpha = 0.78f)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    // GitHub Release update result dialog
    updateCheckResult?.let { result ->
        AlertDialog(
            onDismissRequest = onDismissUpdateDialog,
            title = {
                Text(
                    when (result) {
                        is UpdateCheckResult.UpdateAvailable ->
                            stringResource(R.string.update_available_title, result.latestVersion)
                        is UpdateCheckResult.UpToDate ->
                            stringResource(R.string.about_title)
                        is UpdateCheckResult.Error ->
                            stringResource(R.string.check_app_updates)
                    }
                )
            },
            text = {
                Text(
                    when (result) {
                        is UpdateCheckResult.UpdateAvailable ->
                            result.notes.ifBlank { result.releaseUrl }
                        is UpdateCheckResult.UpToDate ->
                            stringResource(R.string.update_latest_already, result.currentVersion)
                        is UpdateCheckResult.Error ->
                            stringResource(R.string.update_check_failed, result.message)
                    }
                )
            },
            confirmButton = {
                if (result is UpdateCheckResult.UpdateAvailable) {
                    TextButton(
                        onClick = {
                            val targetUrl = result.apkDownloadUrl ?: result.releaseUrl
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                            }
                            onDismissUpdateDialog()
                        }
                    ) {
                        Text(stringResource(R.string.download_update))
                    }
                } else {
                    TextButton(onClick = onDismissUpdateDialog) {
                        Text(stringResource(R.string.ok))
                    }
                }
            },
            dismissButton = {
                if (result is UpdateCheckResult.UpdateAvailable) {
                    TextButton(onClick = onDismissUpdateDialog) {
                        Text(stringResource(R.string.close))
                    }
                }
            }
        )
    }
}
