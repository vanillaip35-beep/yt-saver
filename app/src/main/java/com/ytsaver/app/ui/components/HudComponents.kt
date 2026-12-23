package com.ytsaver.app.ui.components

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.ytsaver.app.core.AppConfig
import com.ytsaver.app.core.MediaPlatform
import com.ytsaver.app.data.model.ScreenBackgroundKey
import com.ytsaver.app.ui.theme.LocalAppearance
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun rememberGifImageLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }
}

@Composable
fun HudScreenBackdrop(
    screenKey: ScreenBackgroundKey,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val appearance = LocalAppearance.current
    val bgColor = Color(appearance.backgroundColorArgb)
    val accent = Color(appearance.accentColorArgb)
    val glow = Color(appearance.glowColorArgb)
    val customBgPath = appearance.screenBackgrounds[screenKey]
        ?: appearance.screenBackgrounds[ScreenBackgroundKey.GLOBAL]
    val hasCustomBg = !customBgPath.isNullOrBlank() && File(customBgPath).exists()
    val gifLoader = rememberGifImageLoader()

    val animDuration = if (appearance.animationSpeed <= 0.05f) {
        1
    } else {
        (14000f / appearance.animationSpeed.coerceIn(0.2f, 2.5f)).toInt().coerceAtLeast(1500)
    }

    val phase = if (appearance.showParticles && appearance.animationSpeed > 0.05f) {
        val transition = rememberInfiniteTransition(label = "hud_particles")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = animDuration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        p
    } else 0f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        // Custom image or animated GIF wallpaper
        if (hasCustomBg) {
            val blurModifier = if (appearance.backgroundBlurDp > 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(appearance.backgroundBlurDp.dp)
            } else {
                Modifier
            }
            AsyncImage(
                model = File(customBgPath!!),
                imageLoader = gifLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
            )
            // Contrast scrim so text remains legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        bgColor.copy(alpha = if (appearance.isLightTheme) 0.45f else 0.52f)
                    )
            )
        } else {
            // Futuristic ambient radial glow
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strength = appearance.neonIntensity.coerceIn(0f, 1.5f)
                if (strength > 0.02f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.14f * strength),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.18f, size.height * 0.15f),
                            radius = size.width * 0.75f
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glow.copy(alpha = 0.12f * strength),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.82f),
                            radius = size.width * 0.8f
                        )
                    )
                }
            }
        }

        // HUD Grid + Particles + Scanlines
        if (appearance.showHudGrid || appearance.showParticles || appearance.showScanlines) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (appearance.showHudGrid) {
                    val step = 36.dp.toPx()
                    val gridColor = accent.copy(alpha = if (appearance.isLightTheme) 0.07f else 0.09f)
                    var x = 0f
                    while (x < size.width) {
                        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        y += step
                    }
                }

                if (appearance.showParticles && appearance.animationSpeed > 0.05f) {
                    val count = 18
                    for (i in 0 until count) {
                        val seed = i * 1.37f
                        val px = ((sin(seed * 3.1f + phase * 6.283f) * 0.5f + 0.5f) * size.width)
                        val py = (((i / count.toFloat()) + phase) % 1f) * size.height
                        val radius = (1.6f + (i % 3) * 1.1f).dp.toPx()
                        val color = if (i % 2 == 0) accent else glow
                        drawCircle(
                            color = color.copy(alpha = 0.25f * appearance.neonIntensity.coerceIn(0.2f, 1.2f)),
                            radius = radius,
                            center = Offset(px, py)
                        )
                    }
                }

                if (appearance.showScanlines) {
                    val lineGap = 6.dp.toPx()
                    val scanColor = Color.Black.copy(alpha = if (appearance.isLightTheme) 0.03f else 0.08f)
                    var sy = 0f
                    while (sy < size.height) {
                        drawLine(scanColor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1.5f)
                        sy += lineGap
                    }
                }
            }
        }

        content()
    }
}

@Composable
fun HudPanel(
    modifier: Modifier = Modifier,
    accentBorder: Boolean = false,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val appearance = LocalAppearance.current
    val surface = Color(appearance.surfaceColorArgb).copy(alpha = appearance.panelOpacity.coerceIn(0.25f, 1f))
    val accent = Color(appearance.accentColorArgb)
    val glow = Color(appearance.glowColorArgb)
    val radius = appearance.cornerRadiusDp.coerceIn(0f, 28f).dp
    val neon = appearance.neonIntensity.coerceIn(0f, 1.5f)

    val borderColor = if (accentBorder) {
        accent.copy(alpha = (0.55f + 0.3f * neon).coerceAtMost(1f))
    } else {
        accent.copy(alpha = (0.22f + 0.18f * neon).coerceAtMost(0.75f))
    }

    val glowModifier = if (neon > 0.05f && accentBorder) {
        Modifier.drawBehind {
            drawIntoCanvas { canvas ->
                val paint = Paint().apply {
                    asFrameworkPaint().apply {
                        isAntiAlias = true
                        color = android.graphics.Color.TRANSPARENT
                        setShadowLayer(
                            (12f * neon).coerceAtLeast(1f),
                            0f,
                            0f,
                            (if (accentBorder) accent else glow).copy(alpha = 0.35f * neon.coerceAtMost(1f)).toArgb()
                        )
                    }
                }
                canvas.drawRoundRect(
                    0f,
                    0f,
                    size.width,
                    size.height,
                    radius.toPx(),
                    radius.toPx(),
                    paint
                )
            }
        }
    } else Modifier

    Surface(
        modifier = modifier
            .then(glowModifier)
            .clip(RoundedCornerShape(radius)),
        shape = RoundedCornerShape(radius),
        color = surface,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(padding),
            content = content
        )
    }
}

@Composable
fun HudButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isPrimary: Boolean = true
) {
    val appearance = LocalAppearance.current
    val accent = Color(appearance.accentColorArgb)
    val glow = Color(appearance.glowColorArgb)
    val onPrimary = if (accent.luminance() > 0.5f) Color.Black else Color.White
    val textColor = Color(appearance.textColorArgb)
    val radius = appearance.cornerRadiusDp.coerceIn(0f, 28f).dp
    val customBtnPath = appearance.customButtonPath?.takeIf { File(it).exists() }
    val gifLoader = rememberGifImageLoader()

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(radius))
            .then(
                if (isPrimary) {
                    Modifier.background(
                        Brush.horizontalGradient(
                            listOf(
                                accent.copy(alpha = if (enabled) 1f else 0.4f),
                                glow.copy(alpha = if (enabled) 0.9f else 0.35f)
                            )
                        )
                    )
                } else {
                    Modifier
                        .background(
                            Color(appearance.surfaceColorArgb).copy(
                                alpha = appearance.panelOpacity.coerceIn(0.3f, 0.95f)
                            )
                        )
                        .border(
                            1.dp,
                            accent.copy(alpha = if (enabled) 0.55f else 0.25f),
                            RoundedCornerShape(radius)
                        )
                }
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isPrimary && customBtnPath != null) {
            AsyncImage(
                model = File(customBtnPath),
                imageLoader = gifLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.55f)
            )
        }
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isPrimary) onPrimary else accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = if (isPrimary) onPrimary else textColor,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HudHeaderBar(
    title: String = AppConfig.APP_NAME,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val appearance = LocalAppearance.current
    val accent = Color(appearance.accentColorArgb)
    val glow = Color(appearance.glowColorArgb)
    val radius = appearance.cornerRadiusDp.coerceIn(0f, 28f).dp
    val headerPath = appearance.customHeaderPath?.takeIf { File(it).exists() }
    val logoPath = appearance.customLogoPath?.takeIf { File(it).exists() }
    val gifLoader = rememberGifImageLoader()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .background(
                Color(appearance.surfaceColorArgb).copy(
                    alpha = appearance.panelOpacity.coerceIn(0.3f, 0.95f)
                )
            )
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(radius))
    ) {
        if (headerPath != null) {
            AsyncImage(
                model = File(headerPath),
                imageLoader = gifLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.38f)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(accent.copy(alpha = 0.25f), glow.copy(alpha = 0.25f)))
                    )
                    .border(1.5.dp, accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (logoPath != null) {
                    AsyncImage(
                        model = File(logoPath),
                        imageLoader = gifLoader,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color(appearance.textColorArgb),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun PlatformBadge(
    platform: MediaPlatform,
    modifier: Modifier = Modifier
) {
    val icon: ImageVector = when (platform) {
        MediaPlatform.YOUTUBE -> Icons.Rounded.PlayArrow
        MediaPlatform.TIKTOK -> Icons.Rounded.MusicNote
        MediaPlatform.INSTAGRAM -> Icons.Rounded.AutoAwesome
        MediaPlatform.FACEBOOK -> Icons.Rounded.Movie
        MediaPlatform.X_TWITTER -> Icons.Rounded.Public
        MediaPlatform.VIMEO -> Icons.Rounded.Videocam
        MediaPlatform.REDDIT -> Icons.Rounded.Public
        MediaPlatform.SOUNDCLOUD -> Icons.Rounded.GraphicEq
        MediaPlatform.TWITCH -> Icons.Rounded.Videocam
        MediaPlatform.OTHER -> Icons.Rounded.Public
    }
    val tint = platform.accentColor
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = platform.displayName,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = platform.displayName,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = tint,
                maxLines = 1
            )
        }
    }
}

private fun Color.luminance(): Float {
    return 0.299f * red + 0.587f * green + 0.114f * blue
}
