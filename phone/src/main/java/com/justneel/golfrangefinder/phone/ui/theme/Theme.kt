package com.justneel.golfrangefinder.phone.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF2D6A35),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB7F0BC),
    onPrimaryContainer = Color(0xFF002109),
    secondary = Color(0xFF8A6D00),
    error = Color(0xFFB3261E),
    background = Color(0xFFF3F6F1),
    onBackground = Color(0xFF0E1A12),
    surface = Color.White,
    onSurface = Color(0xFF0E1A12),
    onSurfaceVariant = Color(0xFF66756B),
    outlineVariant = Color(0xFFE1E8DF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5CC468),
    onPrimary = Color(0xFF00390F),
    primaryContainer = Color(0xFF1B5124),
    onPrimaryContainer = Color(0xFFB7F0BC),
    secondary = Color(0xFFFFD54F),
    error = Color(0xFFFFB4AB),
)

/** Always light for now. Pass `isSystemInDarkTheme()` as [darkTheme] to follow the phone's setting again. */
@Composable
fun GolfRangefinderTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
