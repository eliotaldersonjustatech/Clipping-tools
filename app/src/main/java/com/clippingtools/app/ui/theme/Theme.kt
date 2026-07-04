package com.clippingtools.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF5C518),
    onPrimary = Color(0xFF1A1A1A),
    secondary = Color(0xFF00E5B0),
    onSecondary = Color(0xFF00251C),
    background = Color(0xFF0E0F13),
    onBackground = Color(0xFFEDEDED),
    surface = Color(0xFF181A20),
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF23262F),
    onSurfaceVariant = Color(0xFFB9BDC7),
    error = Color(0xFFFF6B6B),
)

@Composable
fun ClippingToolsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
