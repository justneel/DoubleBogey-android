package com.maphack.doublebogey.holemap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * An arrow for the way the wind blows, turned [towardDegrees] clockwise from the top of the screen. The round maps keep the target up, so an arrow
 * that points up is a wind that pushes the ball toward the pin and one that points down is in the player's face.
 */
@Composable
fun WindArrow(towardDegrees: Float, color: Color, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val arrow = Path().apply {
            moveTo(w * 0.5f, h * 0.04f)
            lineTo(w * 0.92f, h * 0.5f)
            lineTo(w * 0.62f, h * 0.5f)
            lineTo(w * 0.62f, h * 0.96f)
            lineTo(w * 0.38f, h * 0.96f)
            lineTo(w * 0.38f, h * 0.5f)
            lineTo(w * 0.08f, h * 0.5f)
            close()
        }
        rotate(towardDegrees, pivot = Offset(w / 2f, h / 2f)) { drawPath(arrow, color) }
    }
}
