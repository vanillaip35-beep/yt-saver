package com.ytsaver.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ytsaver.app.R
import com.ytsaver.app.data.model.AppIconOption
import com.ytsaver.app.data.model.AppearanceSettings
import com.ytsaver.app.data.model.HudFontOption
import com.ytsaver.app.data.model.ScreenBackgroundKey
import com.ytsaver.app.data.model.ThemePreset
import com.ytsaver.app.data.model.UserSettings
import com.ytsaver.app.ui.components.HudButton
import com.ytsaver.app.ui.components.HudPanel
import com.ytsaver.app.ui.components.HudScreenBackdrop
import com.ytsaver.app.ui.theme.LocalAppearance
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

private enum class ColorTarget {
    ACCENT, BACKGROUND, TEXT, GLOW
}

private enum class PickerTarget {
    SCREEN_BG, LOGO, HEADER, BUTTON
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(
    appearance: AppearanceSettings,
    userSettings: UserSettings,
    onApplyPreset: (ThemePreset) -> Unit,
    onUpdateAppearance: ((AppearanceSettings) -> AppearanceSettings) -> Unit,
    onSetScreenBackground: (ScreenBackgroundKey, Uri?) -> Unit,
    onSetCustomLogo: (Uri?) -> Unit,
    onSetCustomHeader: (Uri?) -> Unit,
    onSetCustomButton: (Uri?) -> Unit,
    onImportFont: (Uri) -> Unit,
    onSwitchAppIcon: (AppIconOption) -> Unit,
    onExportThemeJson: suspend () -> String,
    onImportThemeJson: (String) -> Unit,
    onResetDefault: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localApp = LocalAppearance.current
    val accent = Color(localApp.accentColorArgb)
    val textColor = Color(localApp.textColorArgb)

    var selectedScreenKey by remember { mutableStateOf(ScreenBackgroundKey.GLOBAL) }
    var activePickerTarget by remember { mutableStateOf(PickerTarget.SCREEN_BG) }
    var colorDialogTarget by remember { mutableStateOf<ColorTarget?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            when (activePickerTarget) {
                PickerTarget.SCREEN_BG -> onSetScreenBackground(selectedScreenKey, uri)
                PickerTarget.LOGO -> onSetCustomLogo(uri)
                PickerTarget.HEADER -> onSetCustomHeader(uri)
                PickerTarget.BUTTON -> onSetCustomButton(uri)
            }
        }
    }

    val fontPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportFont(uri)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val jsonText = onExportThemeJson()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonText.toByteArray(Charsets.UTF_8))
                    }
                    onNotify(context.getString(R.string.theme_exported))
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!raw.isNullOrBlank()) onImportThemeJson(raw)
            }
        }
    }

    HudScreenBackdrop(screenKey = ScreenBackgroundKey.APPEARANCE) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.appearance_title),
                style = MaterialTheme.typography.headlineMedium,
                color = textColor
            )

            // 1. Theme Presets
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.theme_presets),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemePreset.CYBER_NEON to stringResource(R.string.preset_cyber_neon),
                            ThemePreset.DARK to stringResource(R.string.preset_dark),
                            ThemePreset.AMOLED to stringResource(R.string.preset_amoled),
                            ThemePreset.LIGHT to stringResource(R.string.preset_light)
                        ).forEach { (preset, label) ->
                            FilterChip(
                                selected = appearance.preset == preset,
                                onClick = { onApplyPreset(preset) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.24f),
                                    selectedLabelColor = accent
                                )
                            )
                        }
                    }
                }
            }

            // 2. Colors (Palette & HEX)
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ColorLens, null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.colors_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ColorSwatchButton(
                            label = stringResource(R.string.color_accent),
                            color = Color(appearance.accentColorArgb),
                            textColor = textColor,
                            onClick = { colorDialogTarget = ColorTarget.ACCENT }
                        )
                        ColorSwatchButton(
                            label = stringResource(R.string.color_background),
                            color = Color(appearance.backgroundColorArgb),
                            textColor = textColor,
                            onClick = { colorDialogTarget = ColorTarget.BACKGROUND }
                        )
                        ColorSwatchButton(
                            label = stringResource(R.string.color_text),
                            color = Color(appearance.textColorArgb),
                            textColor = textColor,
                            onClick = { colorDialogTarget = ColorTarget.TEXT }
                        )
                        ColorSwatchButton(
                            label = stringResource(R.string.color_glow),
                            color = Color(appearance.glowColorArgb),
                            textColor = textColor,
                            onClick = { colorDialogTarget = ColorTarget.GLOW }
                        )
                    }
                }
            }

            // 3. Per-Screen Image / GIF Background
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Image, null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.backgrounds_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            ScreenBackgroundKey.GLOBAL to stringResource(R.string.screen_global),
                            ScreenBackgroundKey.HOME to stringResource(R.string.screen_home),
                            ScreenBackgroundKey.DETAIL to stringResource(R.string.screen_detail),
                            ScreenBackgroundKey.QUEUE to stringResource(R.string.screen_queue),
                            ScreenBackgroundKey.HISTORY to stringResource(R.string.screen_history),
                            ScreenBackgroundKey.APPEARANCE to stringResource(R.string.screen_appearance),
                            ScreenBackgroundKey.SETTINGS to stringResource(R.string.screen_settings)
                        ).forEach { (key, label) ->
                            val hasBg = !appearance.screenBackgrounds[key].isNullOrBlank()
                            FilterChip(
                                selected = selectedScreenKey == key,
                                onClick = { selectedScreenKey = key },
                                label = { Text(if (hasBg) "● $label" else label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.24f),
                                    selectedLabelColor = accent
                                )
                            )
                        }
                    }
                    val activeScreenBg = appearance.screenBackgrounds[selectedScreenKey]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HudButton(
                            text = stringResource(R.string.pick_image_gif),
                            icon = Icons.Rounded.Image,
                            isPrimary = false,
                            onClick = {
                                activePickerTarget = PickerTarget.SCREEN_BG
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (!activeScreenBg.isNullOrBlank()) {
                            IconButton(onClick = { onSetScreenBackground(selectedScreenKey, null) }) {
                                Icon(Icons.Rounded.Clear, stringResource(R.string.clear), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // 4. Custom Logo, Header, Button graphics
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.custom_elements_section),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                    CustomAssetRow(
                        label = stringResource(R.string.custom_logo),
                        hasAsset = !appearance.customLogoPath.isNullOrBlank() && File(appearance.customLogoPath).exists(),
                        onPick = {
                            activePickerTarget = PickerTarget.LOGO
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onClear = { onSetCustomLogo(null) },
                        textColor = textColor
                    )
                    CustomAssetRow(
                        label = stringResource(R.string.custom_header),
                        hasAsset = !appearance.customHeaderPath.isNullOrBlank() && File(appearance.customHeaderPath).exists(),
                        onPick = {
                            activePickerTarget = PickerTarget.HEADER
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onClear = { onSetCustomHeader(null) },
                        textColor = textColor
                    )
                    CustomAssetRow(
                        label = stringResource(R.string.custom_button),
                        hasAsset = !appearance.customButtonPath.isNullOrBlank() && File(appearance.customButtonPath).exists(),
                        onPick = {
                            activePickerTarget = PickerTarget.BUTTON
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onClear = { onSetCustomButton(null) },
                        textColor = textColor
                    )
                }
            }

            // 5. Typography & Custom .ttf
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.FontDownload, null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.typography_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            HudFontOption.DEFAULT_SANS to stringResource(R.string.font_default),
                            HudFontOption.MONOSPACE to stringResource(R.string.font_mono),
                            HudFontOption.SERIF to stringResource(R.string.font_serif),
                            HudFontOption.CONDENSED to stringResource(R.string.font_condensed)
                        ).forEach { (font, label) ->
                            FilterChip(
                                selected = appearance.fontOption == font,
                                onClick = {
                                    onUpdateAppearance { it.copy(fontOption = font) }
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.24f),
                                    selectedLabelColor = accent
                                )
                            )
                        }
                        if (!appearance.customFontPath.isNullOrBlank() && File(appearance.customFontPath).exists()) {
                            FilterChip(
                                selected = appearance.fontOption == HudFontOption.CUSTOM_TTF,
                                onClick = {
                                    onUpdateAppearance { it.copy(fontOption = HudFontOption.CUSTOM_TTF) }
                                },
                                label = { Text(stringResource(R.string.font_custom)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.24f),
                                    selectedLabelColor = accent
                                )
                            )
                        }
                    }
                    HudButton(
                        text = stringResource(R.string.import_ttf),
                        icon = Icons.Rounded.FontDownload,
                        isPrimary = false,
                        onClick = { fontPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    LabeledSlider(
                        label = stringResource(R.string.text_scale, (appearance.textScale * 100).roundToInt()),
                        value = appearance.textScale,
                        range = 0.85f..1.30f,
                        accent = accent,
                        textColor = textColor,
                        onValueChange = { v -> onUpdateAppearance { it.copy(textScale = v) } }
                    )
                }
            }

            // 6. Panels & HUD Effects
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.geometry_effects_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                    }
                    LabeledSlider(
                        label = stringResource(R.string.corner_radius, appearance.cornerRadiusDp.roundToInt()),
                        value = appearance.cornerRadiusDp,
                        range = 0f..28f,
                        accent = accent,
                        textColor = textColor,
                        onValueChange = { v -> onUpdateAppearance { it.copy(cornerRadiusDp = v) } }
                    )
                    LabeledSlider(
                        label = stringResource(R.string.panel_opacity, (appearance.panelOpacity * 100).roundToInt()),
                        value = appearance.panelOpacity,
                        range = 0.25f..1.0f,
                        accent = accent,
                        textColor = textColor,
                        onValueChange = { v -> onUpdateAppearance { it.copy(panelOpacity = v) } }
                    )
                    LabeledSlider(
                        label = stringResource(R.string.panel_blur, appearance.backgroundBlurDp.roundToInt()),
                        value = appearance.backgroundBlurDp,
                        range = 0f..24f,
                        accent = accent,
                        textColor = textColor,
                        onValueChange = { v -> onUpdateAppearance { it.copy(backgroundBlurDp = v) } }
                    )
                    LabeledSlider(
                        label = stringResource(R.string.neon_intensity, (appearance.neonIntensity * 100).roundToInt()),
                        value = appearance.neonIntensity,
                        range = 0f..1.5f,
                        accent = accent,
                        textColor = textColor,
                        onValueChange = { v -> onUpdateAppearance { it.copy(neonIntensity = v) } }
                    )
                    LabeledSlider(
                        label = stringResource(R.string.animation_speed, appearance.animationSpeed),
                        value = appearance.animationSpeed,
                        range = 0f..2.0f,
                        accent = accent,
                        textColor = textColor,
                        onValueChange = { v -> onUpdateAppearance { it.copy(animationSpeed = v) } }
                    )

                    EffectSwitchRow(
                        label = stringResource(R.string.effect_grid),
                        checked = appearance.showHudGrid,
                        accent = accent,
                        textColor = textColor,
                        onCheckedChange = { c -> onUpdateAppearance { it.copy(showHudGrid = c) } }
                    )
                    EffectSwitchRow(
                        label = stringResource(R.string.effect_particles),
                        checked = appearance.showParticles,
                        accent = accent,
                        textColor = textColor,
                        onCheckedChange = { c -> onUpdateAppearance { it.copy(showParticles = c) } }
                    )
                    EffectSwitchRow(
                        label = stringResource(R.string.effect_scanlines),
                        checked = appearance.showScanlines,
                        accent = accent,
                        textColor = textColor,
                        onCheckedChange = { c -> onUpdateAppearance { it.copy(showScanlines = c) } }
                    )
                }
            }

            // 7. Launcher App Icon
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Apps, null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.app_icon_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            AppIconOption.DEFAULT to stringResource(R.string.icon_default),
                            AppIconOption.NEON to stringResource(R.string.icon_neon),
                            AppIconOption.AMOLED to stringResource(R.string.icon_amoled),
                            AppIconOption.LIGHT to stringResource(R.string.icon_light)
                        ).forEach { (option, label) ->
                            FilterChip(
                                selected = userSettings.appIcon == option,
                                onClick = { onSwitchAppIcon(option) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.24f),
                                    selectedLabelColor = accent
                                )
                            )
                        }
                    }
                }
            }

            // 8. Export / Import / Reset
            HudPanel(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.theme_io_section),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HudButton(
                            text = stringResource(R.string.export_theme),
                            icon = Icons.Rounded.Upload,
                            isPrimary = false,
                            onClick = { exportLauncher.launch("ytsaver_theme.json") },
                            modifier = Modifier.weight(1f)
                        )
                        HudButton(
                            text = stringResource(R.string.import_theme),
                            icon = Icons.Rounded.Download,
                            isPrimary = false,
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HudButton(
                        text = stringResource(R.string.reset_default),
                        icon = Icons.Rounded.RestartAlt,
                        isPrimary = false,
                        onClick = onResetDefault,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    colorDialogTarget?.let { target ->
        val currentArgb = when (target) {
            ColorTarget.ACCENT -> appearance.accentColorArgb
            ColorTarget.BACKGROUND -> appearance.backgroundColorArgb
            ColorTarget.TEXT -> appearance.textColorArgb
            ColorTarget.GLOW -> appearance.glowColorArgb
        }
        HexColorPickerDialog(
            initialArgb = currentArgb,
            onDismiss = { colorDialogTarget = null },
            onSelect = { newArgb ->
                onUpdateAppearance { cur ->
                    val lightFlag = if (target == ColorTarget.BACKGROUND) {
                        Color(newArgb).let { (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue) > 0.55f }
                    } else {
                        cur.isLightTheme
                    }
                    when (target) {
                        ColorTarget.ACCENT -> cur.copy(preset = ThemePreset.CUSTOM, accentColorArgb = newArgb)
                        ColorTarget.BACKGROUND -> cur.copy(preset = ThemePreset.CUSTOM, backgroundColorArgb = newArgb, isLightTheme = lightFlag)
                        ColorTarget.TEXT -> cur.copy(preset = ThemePreset.CUSTOM, textColorArgb = newArgb)
                        ColorTarget.GLOW -> cur.copy(preset = ThemePreset.CUSTOM, glowColorArgb = newArgb)
                    }
                }
                colorDialogTarget = null
            }
        )
    }
}

@Composable
private fun ColorSwatchButton(
    label: String,
    color: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(color)
                .border(2.dp, textColor.copy(alpha = 0.5f), CircleShape)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor
        )
    }
}

@Composable
private fun CustomAssetRow(
    label: String,
    hasAsset: Boolean,
    onPick: () -> Unit,
    onClear: () -> Unit,
    textColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (hasAsset) "● $label" else label,
            style = MaterialTheme.typography.bodyMedium,
            color = textColor,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onPick) {
            Text(stringResource(R.string.pick_image_gif))
        }
        if (hasAsset) {
            IconButton(onClick = onClear) {
                Icon(Icons.Rounded.Clear, stringResource(R.string.clear), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    textColor: Color,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = textColor)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = accent.copy(alpha = 0.2f)
            )
        )
    }
}

@Composable
private fun EffectSwitchRow(
    label: String,
    checked: Boolean,
    accent: Color,
    textColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = textColor)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = accent)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HexColorPickerDialog(
    initialArgb: Long,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit
) {
    val swatches = listOf(
        0xFF00F0FF, 0xFFB026FF, 0xFFFF2A85, 0xFF00E676,
        0xFF4C9AFF, 0xFFFF9100, 0xFFFF1744, 0xFF080C18,
        0xFF12141A, 0xFF000000, 0xFFF3F6FC, 0xFFFFFFFF,
        0xFFEAF6FF, 0xFF111827, 0xFF0288D1, 0xFF7C4DFF
    )
    var hexText by remember {
        mutableStateOf(String.format("#%06X", (initialArgb and 0xFFFFFFL)))
    }
    val parsedColor = remember(hexText) {
        val clean = hexText.trim().removePrefix("#")
        if (clean.length == 6 || clean.length == 8) {
            runCatching {
                val full = if (clean.length == 6) "FF$clean" else clean
                full.toLong(16)
            }.getOrNull()
        } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.colors_section)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    swatches.forEach { argb ->
                        Surface(
                            shape = CircleShape,
                            color = Color(argb),
                            border = BorderStroke(1.5.dp, Color.Gray.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .size(34.dp)
                                .clickable {
                                    hexText = String.format("#%06X", (argb and 0xFFFFFFL))
                                }
                        ) {}
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(parsedColor ?: initialArgb))
                            .border(1.dp, Color.Gray, RoundedCornerShape(8.dp))
                    )
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { hexText = it },
                        label = { Text(stringResource(R.string.hex_input_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSelect(parsedColor ?: initialArgb) }
            ) {
                Text(stringResource(R.string.apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
