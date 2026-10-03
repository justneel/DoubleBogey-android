package com.justneel.golfrangefinder.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

/** Colors used by the hole map, matching the design mocks. */
object GolfColors {
    val Rough = Color(0xFF0A140C)
    val Fairway = Color(0xFF2D6A35)
    val FairwayEdge = Color(0xFF3D8A48)
    val Green = Color(0xFF5CC468)
    val GreenEdge = Color(0xFF9BE8A3)
    val Sand = Color(0xFFE2CF94)
    val SandEdge = Color(0xFFF4E8BD)
    val Water = Color(0xFF2F7FD1)
    val WaterEdge = Color(0xFF66AEF2)
    val Accent = Color(0xFFFFD54F)
    val Player = Color(0xFF4DA3FF)
    val Pin = Color(0xFFFF5252)
    val GoodHit = Color(0xFF2D6A35)
    val BadHit = Color(0xFF7A2A2A)
    val Muted = Color(0xFF9BD3A0)
}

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
