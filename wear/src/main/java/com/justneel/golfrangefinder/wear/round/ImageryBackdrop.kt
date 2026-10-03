package com.justneel.golfrangefinder.wear.round

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import com.justneel.golfrangefinder.shared.scene.ScenePlacement
import com.justneel.golfrangefinder.wear.data.imagery.CourseImagery

/** How much color the imagery keeps outside the highlighted area, and how dark the scrim over it is. */
private const val DIM_SATURATION = 0.35f
private const val DIM_SCRIM_ALPHA = 0.6f

/** The highlighted area is shown a little more vivid than the photo. */
private const val HIGHLIGHT_SATURATION = 1.25f

/** How far the soft edge of the highlighted area reaches. */
private const val HIGHLIGHT_BUFFER_METERS = 10.0
private const val MIN_BUFFER_UNITS = 5f

/**
 * Draws aerial imagery across the whole screen, dimmed, with some areas left bright.
 *
 * [drawMask] draws the bright areas in opaque white. It's given the width of the soft edge, in pixels, so it can
 * fade the shapes out over that distance. Anywhere it doesn't draw stays dim.
 */
internal fun DrawScope.drawImageryBackdrop(
    placement: ScenePlacement,
    imagery: CourseImagery,
    scale: Float,
    offset: Offset,
    drawMask: DrawScope.(edgeWidth: Float) -> Unit,
) {
    fun unitsToPx(x: Double, y: Double) = Offset(offset.x + x.toFloat() * scale, offset.y + y.toFloat() * scale)

    // The imagery as an affine transform: image pixels to screen pixels.
    val bounds = imagery.bounds
    val northWest = placement.toScreen(bounds.northWest).let { unitsToPx(it.x, it.y) }
    val northEast = placement.toScreen(bounds.northEast).let { unitsToPx(it.x, it.y) }
    val southWest = placement.toScreen(bounds.southWest).let { unitsToPx(it.x, it.y) }
    val matrix = Matrix(
        floatArrayOf(
            (northEast.x - northWest.x) / bounds.width, (northEast.y - northWest.y) / bounds.width, 0f, 0f,
            (southWest.x - northWest.x) / bounds.height, (southWest.y - northWest.y) / bounds.height, 0f, 0f,
            0f, 0f, 1f, 0f,
            northWest.x, northWest.y, 0f, 1f,
        ),
    )
    fun drawImagery(filter: ColorFilter?) = withTransform({ transform(matrix) }) {
        drawImage(imagery.image, filterQuality = FilterQuality.Medium, colorFilter = filter)
    }

    // Everything: muted and darkened.
    drawImagery(ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(DIM_SATURATION) }))
    drawRect(Color.Black.copy(alpha = DIM_SCRIM_ALPHA))

    // The highlighted areas: full brightness. DstIn keeps the bright image only where the mask is drawn.
    val edgeWidth = (HIGHLIGHT_BUFFER_METERS * placement.unitsPerMeter).toFloat().coerceAtLeast(MIN_BUFFER_UNITS) * scale
    drawIntoCanvas { canvas ->
        val area = Rect(Offset.Zero, size)
        canvas.saveLayer(area, Paint())
        drawImagery(ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(HIGHLIGHT_SATURATION) }))
        canvas.saveLayer(area, Paint().apply { blendMode = BlendMode.DstIn })
        drawMask(edgeWidth)
        canvas.restore()
        canvas.restore()
    }
}
