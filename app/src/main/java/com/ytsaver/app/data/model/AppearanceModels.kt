package com.ytsaver.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemePreset {
    CYBER_NEON,
    DARK,
    AMOLED,
    LIGHT,
    CUSTOM
}

@Serializable
enum class HudFontOption {
    DEFAULT_SANS,
    MONOSPACE,
    SERIF,
    CONDENSED,
    CUSTOM_TTF
}

@Serializable
enum class ScreenBackgroundKey {
    GLOBAL,
    HOME,
    DETAIL,
    QUEUE,
    HISTORY,
    APPEARANCE,
    SETTINGS
}

@Serializable
enum class AppIconOption(val aliasSuffix: String) {
    DEFAULT("LauncherDefault"),
    NEON("LauncherNeon"),
    AMOLED("LauncherAmoled"),
    LIGHT("LauncherLight")
}

@Serializable
data class AppearanceSettings(
    val preset: ThemePreset = ThemePreset.CYBER_NEON,
    val accentColorArgb: Long = 0xFF00F0FF,
    val backgroundColorArgb: Long = 0xFF080C18,
    val surfaceColorArgb: Long = 0xFF10182E,
    val textColorArgb: Long = 0xFFEAF6FF,
    val glowColorArgb: Long = 0xFFB026FF,
    val isLightTheme: Boolean = false,

    // Per-screen copied internal file paths (images or GIFs)
    val screenBackgrounds: Map<ScreenBackgroundKey, String> = emptyMap(),

    // Custom UI element image paths in app internal storage
    val customLogoPath: String? = null,
    val customHeaderPath: String? = null,
    val customButtonPath: String? = null,

    // Typography
    val fontOption: HudFontOption = HudFontOption.DEFAULT_SANS,
    val customFontPath: String? = null,
    val textScale: Float = 1.0f,

    // Geometry & HUD effects
    val cornerRadiusDp: Float = 16f,
    val panelOpacity: Float = 0.82f,
    val backgroundBlurDp: Float = 0f,
    val neonIntensity: Float = 0.85f,
    val animationSpeed: Float = 1.0f,
    val showHudGrid: Boolean = true,
    val showParticles: Boolean = true,
    val showScanlines: Boolean = true
) {
    companion object {
        fun forPreset(preset: ThemePreset): AppearanceSettings = when (preset) {
            ThemePreset.CYBER_NEON -> AppearanceSettings(
                preset = ThemePreset.CYBER_NEON,
                accentColorArgb = 0xFF00F0FF,
                backgroundColorArgb = 0xFF080C18,
                surfaceColorArgb = 0xFF10182E,
                textColorArgb = 0xFFEAF6FF,
                glowColorArgb = 0xFFB026FF,
                isLightTheme = false,
                neonIntensity = 0.85f,
                showHudGrid = true,
                showParticles = true,
                showScanlines = true
            )

            ThemePreset.DARK -> AppearanceSettings(
                preset = ThemePreset.DARK,
                accentColorArgb = 0xFF4C9AFF,
                backgroundColorArgb = 0xFF12141A,
                surfaceColorArgb = 0xFF1D202A,
                textColorArgb = 0xFFF2F4F8,
                glowColorArgb = 0xFF4C9AFF,
                isLightTheme = false,
                neonIntensity = 0.35f,
                showHudGrid = false,
                showParticles = false,
                showScanlines = false
            )

            ThemePreset.AMOLED -> AppearanceSettings(
                preset = ThemePreset.AMOLED,
                accentColorArgb = 0xFF00E676,
                backgroundColorArgb = 0xFF000000,
                surfaceColorArgb = 0xFF0A0A0D,
                textColorArgb = 0xFFFFFFFF,
                glowColorArgb = 0xFF00E676,
                isLightTheme = false,
                panelOpacity = 0.94f,
                neonIntensity = 0.55f,
                showHudGrid = true,
                showParticles = false,
                showScanlines = false
            )

            ThemePreset.LIGHT -> AppearanceSettings(
                preset = ThemePreset.LIGHT,
                accentColorArgb = 0xFF1565C0,
                backgroundColorArgb = 0xFFF3F6FC,
                surfaceColorArgb = 0xFFFFFFFF,
                textColorArgb = 0xFF111827,
                glowColorArgb = 0xFF0288D1,
                isLightTheme = true,
                panelOpacity = 0.92f,
                neonIntensity = 0.2f,
                showHudGrid = false,
                showParticles = false,
                showScanlines = false
            )

            ThemePreset.CUSTOM -> AppearanceSettings(preset = ThemePreset.CUSTOM)
        }
    }
}

@Serializable
data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val preferredCodec: VideoCodecPreference = VideoCodecPreference.AUTO_GALLERY,
    val maxConcurrentDownloads: Int = 2,
    val wifiOnly: Boolean = false,
    val autoUpdateYtDlp: Boolean = true,
    val safTreeUri: String? = null,
    val safFolderLabel: String? = null,
    val filenameTemplate: String = "{title}",
    val appIcon: AppIconOption = AppIconOption.DEFAULT
)
