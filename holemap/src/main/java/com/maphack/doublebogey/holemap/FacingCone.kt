package com.maphack.doublebogey.holemap

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate

/**
 * The way the player faces: a soft blue cone from [center], turned [degrees] clockwise from the top of the screen. The maps that
 * guide the player to a tee keep the tee up and use this to show which way they are looking.
 */
internal fun DrawScope.drawFacingCone(center: Offset, degrees: Float, scale: Float) {
    val reach = 30f * scale
    val spread = reach * 0.36f
    val cone = Path().apply {
        moveTo(center.x, center.y)
        lineTo(center.x - spread, center.y - reach)
        lineTo(center.x + spread, center.y - reach)
        close()
    }
    rotate(degrees, pivot = center) { drawPath(cone, GolfColors.Player.copy(alpha = 0.32f)) }
}
