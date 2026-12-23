package com.ytsaver.app.ui.theme

import android.graphics.Typeface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ytsaver.app.data.model.AppearanceSettings
import com.ytsaver.app.data.model.HudFontOption
import java.io.File

val LocalAppearance = compositionLocalOf { AppearanceSettings() }

@Composable
fun YtSaverTheme(
    appearance: AppearanceSettings,
    content: @Composable () -> Unit
) {
    val accent = Color(appearance.accentColorArgb)
    val background = Color(appearance.backgroundColorArgb)
    val surface = Color(appearance.surfaceColorArgb)
    val text = Color(appearance.textColorArgb)
    val glow = Color(appearance.glowColorArgb)

    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White

    val colorScheme = if (appearance.isLightTheme) {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            secondary = glow,
            onSecondary = if (glow.luminance() > 0.5f) Color.Black else Color.White,
            background = background,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = surface.copy(alpha = 0.85f),
            onSurfaceVariant = text.copy(alpha = 0.72f),
            outline = accent.copy(alpha = 0.4f),
            error = Color(0xFFD32F2F),
            onError = Color.White
        )
    } else {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            secondary = glow,
            onSecondary = if (glow.luminance() > 0.5f) Color.Black else Color.White,
            background = background,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = surface.copy(alpha = 0.85f),
            onSurfaceVariant = text.copy(alpha = 0.74f),
            outline = accent.copy(alpha = 0.45f),
            error = Color(0xFFFF5252),
            onError = Color.Black
        )
    }

    val fontFamily = remember(appearance.fontOption, appearance.customFontPath) {
        when (appearance.fontOption) {
            HudFontOption.DEFAULT_SANS -> FontFamily.SansSerif
            HudFontOption.MONOSPACE -> FontFamily.Monospace
            HudFontOption.SERIF -> FontFamily.Serif
            HudFontOption.CONDENSED -> FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
            HudFontOption.CUSTOM_TTF -> {
                val path = appearance.customFontPath
                val customTypeface = if (!path.isNullOrBlank() && File(path).exists()) {
                    runCatching { Typeface.createFromFile(path) }.getOrNull()
                } else null
                if (customTypeface != null) FontFamily(customTypeface) else FontFamily.SansSerif
            }
        }
    }

    val scale = appearance.textScale.coerceIn(0.8f, 1.35f)
    val typography = remember(fontFamily, scale) {
        Typography(
            headlineMedium = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (24 * scale).sp,
                lineHeight = (30 * scale).sp
            ),
            titleLarge = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (20 * scale).sp,
                lineHeight = (26 * scale).sp
            ),
            titleMedium = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (16 * scale).sp,
                lineHeight = (22 * scale).sp
            ),
            bodyLarge = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = (15 * scale).sp,
                lineHeight = (21 * scale).sp
            ),
            bodyMedium = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = (13.5f * scale).sp,
                lineHeight = (19 * scale).sp
            ),
            labelLarge = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (13 * scale).sp,
                lineHeight = (18 * scale).sp
            ),
            labelSmall = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = (11 * scale).sp,
                lineHeight = (15 * scale).sp
            )
        )
    }

    val r = appearance.cornerRadiusDp.coerceIn(0f, 28f)
    val shapes = remember(r) {
        Shapes(
            small = RoundedCornerShape((r * 0.6f).dp),
            medium = RoundedCornerShape(r.dp),
            large = RoundedCornerShape((r * 1.25f).dp)
        )
    }

    CompositionLocalProvider(LocalAppearance provides appearance) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
