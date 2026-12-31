package com.personal.gamelauncher.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Centralized H18 design tokens — zero hardcoded hex colors in UI screens.
 * Dark, flat, technical-tool aesthetic built on an 8dp spacing grid.
 */
object H18Colors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF0D1117)
    val SurfaceGlass = Color(0xE00D1117) // frosted dark surface (~88% opacity)
    val Border = Color(0xFF1F2933)
    val Primary = Color(0xFF0A84D6)
    val OnPrimary = Color(0xFF000000)
    val AccentLight = Color(0xFF4DB8FF)
    val TextPrimary = Color(0xFFF2F5F7)
    val TextSecondary = Color(0xFF9AA5B1)
    val Error = Color(0xFFEF4444)
    val OnError = Color(0xFF000000)
    val Scrim = Color(0xCC000000)
    val CoverGridLine = Color(0xFF1A2530)
}

object H18Spacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

private val H18DarkScheme = darkColorScheme(
    primary = H18Colors.Primary,
    onPrimary = H18Colors.OnPrimary,
    primaryContainer = H18Colors.Surface,
    onPrimaryContainer = H18Colors.AccentLight,
    secondary = H18Colors.AccentLight,
    onSecondary = H18Colors.Background,
    tertiary = H18Colors.AccentLight,
    background = H18Colors.Background,
    onBackground = H18Colors.TextPrimary,
    surface = H18Colors.Surface,
    onSurface = H18Colors.TextPrimary,
    surfaceVariant = H18Colors.Surface,
    onSurfaceVariant = H18Colors.TextSecondary,
    outline = H18Colors.Border,
    outlineVariant = H18Colors.Border,
    error = H18Colors.Error,
    onError = H18Colors.OnError,
    errorContainer = H18Colors.Surface,
    onErrorContainer = H18Colors.Error
)

/** Strictly 4 font sizes (20 / 15 / 13 / 11 sp) and 2 weights (Regular / SemiBold-Bold) */
private val H18Typography = Typography(
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        color = H18Colors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = H18Colors.TextPrimary
    ),
    titleSmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        color = H18Colors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        color = H18Colors.TextPrimary
    ),
    bodySmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        color = H18Colors.TextSecondary
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Normal,
        fontFamily = FontFamily.Monospace
    )
)

private val H18Shapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

@Composable
fun GameLauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = H18DarkScheme,
        typography = H18Typography,
        shapes = H18Shapes,
        content = content
    )
}
