package com.ytsaver.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.ytsaver.app.R
import com.ytsaver.app.core.MediaPlatform
import com.ytsaver.app.core.PlatformDetector
import com.ytsaver.app.data.model.ScreenBackgroundKey
import com.ytsaver.app.engine.EngineState
import com.ytsaver.app.engine.OEmbedMetadata
import com.ytsaver.app.ui.components.HudButton
import com.ytsaver.app.ui.components.HudHeaderBar
import com.ytsaver.app.ui.components.HudPanel
import com.ytsaver.app.ui.components.HudScreenBackdrop
import com.ytsaver.app.ui.components.PlatformBadge
import com.ytsaver.app.ui.theme.LocalAppearance
import com.ytsaver.app.ui.viewmodel.AnalysisUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    urlInput: String,
    clipboardUrl: String?,
    oEmbedPreview: OEmbedMetadata?,
    engineState: EngineState,
    analysisState: AnalysisUiState,
    onUrlChange: (String) -> Unit,
    onAnalyze: (String) -> Unit,
    onDismissError: () -> Unit
) {
    val appearance = LocalAppearance.current
    val accent = Color(appearance.accentColorArgb)
    val textColor = Color(appearance.textColorArgb)
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var showTechDetails by remember { mutableStateOf(false) }

    val detectedPlatform = remember(urlInput) {
        if (PlatformDetector.isValidUrl(urlInput)) PlatformDetector.detect(urlInput) else null
    }

    HudScreenBackdrop(screenKey = ScreenBackgroundKey.HOME) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            HudHeaderBar(
                subtitle = stringResource(R.string.home_subtitle)
            )

            // Engine readiness / update indicator
            HudPanel(padding = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when {
                            engineState.isInitializing -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = accent
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.engine_initializing),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = textColor
                                )
                            }
                            engineState.isUpdating -> {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.engine_updating),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent
                                )
                            }
                            engineState.isReady -> {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF00E676),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.engine_ready),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = textColor
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = engineState.initError ?: "Engine error",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (engineState.version.isNotBlank()) {
                        Text(
                            text = "yt-dlp ${engineState.version}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }
            }

            // Clipboard auto-detection chip
            AnimatedVisibility(visible = !clipboardUrl.isNullOrBlank()) {
                clipboardUrl?.let { clip ->
                    HudPanel(accentBorder = true, padding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = accent
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.clipboard_detected_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent
                                )
                                Text(
                                    text = clip,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textColor.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HudButton(
                                text = stringResource(R.string.clipboard_paste_analyze),
                                onClick = {
                                    onUrlChange(clip)
                                    onAnalyze(clip)
                                }
                            )
                        }
                    }
                }
            }

            // Main URL Input HUD Card
            HudPanel(accentBorder = true, padding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "URL TARGET",
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                        if (detectedPlatform != null) {
                            PlatformBadge(platform = detectedPlatform)
                        }
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = onUrlChange,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.url_hint),
                                color = textColor.copy(alpha = 0.45f)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(appearance.cornerRadiusDp.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = accent.copy(alpha = 0.35f),
                            focusedTextColor = textColor,
                            unfocusedTextColor = textColor,
                            cursorColor = accent
                        ),
                        trailingIcon = {
                            if (urlInput.isNotEmpty()) {
                                IconButton(onClick = { onUrlChange("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = stringResource(R.string.clear),
                                        tint = textColor.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboard?.hide()
                                onAnalyze(urlInput)
                            }
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HudButton(
                            text = stringResource(R.string.paste),
                            icon = Icons.Rounded.ContentPaste,
                            isPrimary = false,
                            onClick = {
                                val clipText = clipboard.getText()?.text
                                val extracted = PlatformDetector.extractFirstUrl(clipText) ?: clipText.orEmpty()
                                if (extracted.isNotBlank()) {
                                    onUrlChange(extracted)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        HudButton(
                            text = stringResource(R.string.find),
                            icon = Icons.Rounded.Search,
                            isPrimary = true,
                            enabled = analysisState !is AnalysisUiState.Loading,
                            onClick = {
                                keyboard?.hide()
                                onAnalyze(urlInput)
                            },
                            modifier = Modifier.weight(1.2f)
                        )
                    }

                    if (analysisState is AnalysisUiState.Loading) {
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = accent,
                            trackColor = accent.copy(alpha = 0.15f)
                        )
                        Text(
                            text = stringResource(R.string.analyzing_link),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }
            }

            // Instant oEmbed preview card while/after pasting URL
            AnimatedVisibility(
                visible = oEmbedPreview != null &&
                    (analysisState is AnalysisUiState.Idle || analysisState is AnalysisUiState.Loading)
            ) {
                oEmbedPreview?.let { preview ->
                    HudPanel(
                        accentBorder = true,
                        padding = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAnalyze(preview.url) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!preview.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = preview.thumbnailUrl,
                                    contentDescription = preview.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 96.dp, height = 58.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                PlatformBadge(platform = preview.platform)
                                if (preview.title.isNotBlank()) {
                                    Text(
                                        text = preview.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = textColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (preview.author.isNotBlank()) {
                                    Text(
                                        text = preview.author,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textColor.copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Friendly error panel
            if (analysisState is AnalysisUiState.Error) {
                HudPanel(padding = 14.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = analysisState.error.userMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissError) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = stringResource(R.string.close),
                                    tint = textColor.copy(alpha = 0.6f)
                                )
                            }
                        }
                        if (!analysisState.error.technicalDetails.isNullOrBlank()) {
                            TextButton(onClick = { showTechDetails = !showTechDetails }) {
                                Text(stringResource(R.string.show_details), color = accent)
                            }
                            if (showTechDetails) {
                                Text(
                                    text = analysisState.error.technicalDetails,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textColor.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }

            // Supported platforms showcase
            HudPanel(padding = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.supported_platforms),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MediaPlatform.entries
                            .filter { it != MediaPlatform.OTHER }
                            .forEach { platform ->
                                PlatformBadge(platform = platform)
                            }
                    }
                }
            }
        }
    }
}
