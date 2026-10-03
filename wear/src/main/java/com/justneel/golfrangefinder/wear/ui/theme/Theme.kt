package com.justneel.golfrangefinder.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

private val GolfColorScheme = ColorScheme(
    primary = Color(0xFF5CC468),
    onPrimary = Color(0xFF00210A),
    primaryContainer = Color(0xFF2D6A35),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFFFD54F),
    onSecondary = Color(0xFF241A00),
    surfaceContainer = Color(0xFF1A241C),
    surfaceContainerHigh = Color(0xFF26302A),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFFCFD8CF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
)

@Composable
fun GolfRangefinderTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = GolfColorScheme, content = content)
}
