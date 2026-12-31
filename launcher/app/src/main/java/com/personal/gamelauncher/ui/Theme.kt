package com.personal.gamelauncher.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkPalette = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF062133),
    primaryContainer = Color(0xFF0E3A54),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF052E1E),
    tertiary = Color(0xFFFBBF24),
    background = Color(0xFF0F141B),
    onBackground = Color(0xFFE5EDF5),
    surface = Color(0xFF171E28),
    onSurface = Color(0xFFE5EDF5),
    surfaceVariant = Color(0xFF212B38),
    onSurfaceVariant = Color(0xFF9FB0C3),
    outline = Color(0xFF334155),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0808)
)

@Composable
fun GameLauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content
    )
}
