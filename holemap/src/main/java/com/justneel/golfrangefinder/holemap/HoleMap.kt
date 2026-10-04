package com.justneel.golfrangefinder.holemap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.justneel.golfrangefinder.shared.scene.ScreenPoint
import com.justneel.golfrangefinder.shared.scene.HoleScene
import kotlin.math.roundToInt

/** Draws a [HoleScene]: the hole from the player's position, with distance labels. */
@Composable
fun HoleMap(scene: HoleScene, imagery: HoleImagery? = null, modifier: Modifier = Modifier.fillMaxSize()) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier) {
        // The scene is laid out in a rectangle of scene.width by scene.height units. Scale it to fit the canvas and center it.
        val scale = minOf(size.width / scene.width.toFloat(), size.height / scene.height.toFloat())
        val offset = Offset((size.width - scene.width.toFloat() * scale) / 2f, (size.height - scene.height.toFloat() * scale) / 2f)
        fun ScreenPoint.px() = Offset(offset.x + x.toFloat() * scale, offset.y + y.toFloat() * scale)
        fun List<ScreenPoint>.path() = map { it.px() }.smoothClosedPath()

        if (imagery != null) {
            drawAerialMap(scene, imagery, scale, offset)
        } else {
            scene.fairways.forEach {
                drawPolygon(it.path(), GolfColors.Fairway, GolfColors.FairwayEdge, 1.2f * scale)
            }
            scene.water.forEach { drawPolygon(it.outline.path(), GolfColors.Water, GolfColors.WaterEdge, scale) }
            scene.green?.let { drawPolygon(it.path(), GolfColors.Green, GolfColors.GreenEdge, 1.6f * scale) }
            scene.bunkers.forEach { drawPolygon(it.outline.path(), GolfColors.Sand, GolfColors.SandEdge, scale) }
        }

        // Line of play.
        val line = Path().apply {
            scene.line.forEachIndexed { i, p -> if (i == 0) moveTo(p.px().x, p.px().y) else lineTo(p.px().x, p.px().y) }
        }
        drawPath(
            line,
            Color.White.copy(alpha = 0.75f),
            style = Stroke(
                width = 1.2f * scale,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * scale, 3f * scale)),
            ),
        )

        scene.pin?.px()?.let { drawPin(it, scale) }

        // Distance labels sit on the thing they measure: the near distance below a feature, the far distance above it.
        // They're placed in priority order, and each moves aside if it would cover one already placed.
        val labels = mutableListOf<PlacedLabel>()
        fun place(text: String, color: Color, anchor: Offset, below: Boolean) {
            val size = measurePill(textMeasurer, text, scale, density)
            val gap = 1.5f * scale
            val baseY = if (below) anchor.y + gap + size.height / 2 else anchor.y - gap - size.height / 2
            val step = size.width + gap
            val candidates = listOf(
                Offset(anchor.x, baseY),
                Offset(anchor.x - step, baseY), Offset(anchor.x + step, baseY),
                Offset(anchor.x, baseY + if (below) size.height else -size.height),
                Offset(anchor.x - step, baseY + if (below) size.height else -size.height),
                Offset(anchor.x + step, baseY + if (below) size.height else -size.height),
            )
            val center = candidates.firstOrNull { c ->
                val rect = Rect(Offset(c.x - size.width / 2, c.y - size.height / 2), size)
                labels.none { it.rect.overlaps(rect) } && rect.left >= 0f && rect.right <= this.size.width
            } ?: candidates.first()
            labels += PlacedLabel(text, color, Rect(Offset(center.x - size.width / 2, center.y - size.height / 2), size))
        }
        fun placeFeature(outline: List<ScreenPoint>, near: Int, far: Int, color: Color, showFar: Boolean = true) {
            val top = outline.minBy { it.y }.px()
            val bottom = outline.maxBy { it.y }.px()
            val x = outline.map { it.px().x }.average().toFloat()
            // Standing on or past the front edge, the near distance is zero or negative. It says nothing, so it's skipped.
            if (near > 0) place("$near", color, Offset(x, bottom.y), below = true)
            if (showFar && far != near && far > 0) place("$far", color, Offset(x, top.y), below = false)
        }

        scene.green?.let { green ->
            scene.greenDistances?.let { d -> placeFeature(green, d.frontYards.roundToInt(), d.backYards.roundToInt(), Color.White) }
        }
        // A bunker beside the green is already covered by the green's own distances, and its labels would crowd them.
        scene.bunkers.filterNot { it.nearGreen }.forEach { placeFeature(it.outline, it.frontYards, it.carryYards, GolfColors.SandEdge, showFar = !it.pastGreenFront) }
        // A hazard that runs past the front of the green doesn't have to be carried, so only its near distance shows.
        scene.water.forEach { placeFeature(it.outline, it.frontYards, it.carryYards, Color(0xFF9CCBFF), showFar = !it.pastGreenFront) }
        scene.doglegs.forEach { dogleg ->
            val p = dogleg.point.px()
            drawDiamond(p, 4.5f * scale)
            val right = dogleg.point.x >= scene.player.x
            val size = measurePill(textMeasurer, "${dogleg.yardsFromPlayer}", scale, density)
            val center = Offset(p.x + (if (right) 1 else -1) * (size.width / 2 + 7f * scale), p.y)
            labels += PlacedLabel("${dogleg.yardsFromPlayer}", GolfColors.Accent, Rect(Offset(center.x - size.width / 2, center.y - size.height / 2), size))
        }
        labels.forEach { drawPill(textMeasurer, it, scale, density) }

        // The player: a halo for GPS uncertainty, then the position dot.
        val player = scene.player.px()
        drawCircle(GolfColors.Player.copy(alpha = 0.28f), radius = scene.accuracyRadius.toFloat() * scale, center = player)
        drawCircle(Color.White, radius = 4.5f * scale, center = player)
        drawCircle(Color(0xFF2F7BD6), radius = 4.5f * scale, center = player, style = Stroke(2f * scale))
    }
}

/**
 * Draws aerial imagery across the whole screen, dimmed. The hole's own features (fairway, green, bunkers,
 * water) are cut out of the dimming, so the area the player is working with stands out.
 */
private fun DrawScope.drawAerialMap(scene: HoleScene, imagery: HoleImagery, scale: Float, offset: Offset) {
    fun ScreenPoint.px() = Offset(offset.x + x.toFloat() * scale, offset.y + y.toFloat() * scale)
    fun List<ScreenPoint>.path() = map { it.px() }.smoothClosedPath()

    val features = buildList {
        addAll(scene.fairways)
        scene.green?.let { add(it) }
        addAll(scene.bunkers.map { it.outline })
        addAll(scene.water.map { it.outline })
    }
    val highlight = features.takeIf { it.isNotEmpty() }
        ?.map { it.path() }?.reduce { a, b -> Path.combine(PathOperation.Union, a, b) }
    val line = Path().apply {
        scene.line.forEachIndexed { i, p -> if (i == 0) moveTo(p.px().x, p.px().y) else lineTo(p.px().x, p.px().y) }
    }

    drawImageryBackdrop(scene.placement, imagery, scale, offset) { edge ->
        // A thin fairway would leave a sliver of bright imagery, so the line of play gets a corridor of at
        // least MIN_HIGHLIGHT_WIDTH_UNITS. It's drawn with the same soft edge as the features.
        val corridor = MIN_HIGHLIGHT_WIDTH_UNITS * scale
        listOf(1f to 0.3f, 0.66f to 0.3f, 0.33f to 0.4f).forEach { (fraction, alpha) ->
            val color = Color.White.copy(alpha = alpha)
            highlight?.let { drawPath(it, color, style = Stroke(width = edge * fraction, join = StrokeJoin.Round)) }
            drawPath(line, color, style = Stroke(width = corridor + edge * fraction, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        highlight?.let { drawPath(it, Color.White) }
        drawPath(line, Color.White, style = Stroke(width = corridor, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    // Mark where the fairway is, whatever the width of the bright corridor.
    scene.fairways.forEach {
        val outline = it.path()
        drawPath(outline, GolfColors.Fairway.copy(alpha = 0.22f))
        drawPath(outline, GolfColors.FairwayEdge, style = Stroke(width = 1.4f * scale, join = StrokeJoin.Round))
    }
    scene.green?.let {
        drawPath(it.path(), GolfColors.Green.copy(alpha = 0.22f))
        drawPath(it.path(), GolfColors.GreenEdge, style = Stroke(width = 1.6f * scale, join = StrokeJoin.Round))
    }
    scene.bunkers.forEach {
        drawPath(it.outline.path(), GolfColors.SandEdge, style = Stroke(width = scale, join = StrokeJoin.Round))
    }
    scene.water.forEach {
        drawPath(it.outline.path(), GolfColors.WaterEdge, style = Stroke(width = scale, join = StrokeJoin.Round))
    }
}

/** The bright corridor along the line of play is never narrower than this, so a thin fairway still gets a usable view. */
private const val MIN_HIGHLIGHT_WIDTH_UNITS = 56f

/**
 * A closed shape with its corners rounded. Each corner becomes a curve that starts and ends at the midpoints
 * of the two edges meeting there, so a sharp outline reads as a smooth one.
 */
fun List<Offset>.smoothClosedPath(): Path {
    if (size < 3) return Path().apply { forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    fun mid(a: Offset, b: Offset) = Offset((a.x + b.x) / 2, (a.y + b.y) / 2)
    return Path().apply {
        val start = mid(this@smoothClosedPath[0], this@smoothClosedPath[1])
        moveTo(start.x, start.y)
        for (i in 1..size) {
            val corner = this@smoothClosedPath[i % size]
            val end = mid(corner, this@smoothClosedPath[(i + 1) % size])
            quadraticTo(corner.x, corner.y, end.x, end.y)
        }
        close()
    }
}

private fun DrawScope.drawPolygon(path: Path, fill: Color, edge: Color, edgeWidth: Float) {
    drawPath(path, fill)
    drawPath(path, edge, style = Stroke(width = edgeWidth, join = StrokeJoin.Round, cap = StrokeCap.Round))
}

private fun DrawScope.drawPin(base: Offset, scale: Float) {
    val top = Offset(base.x, base.y - 11f * scale)
    drawLine(Color.White, base, top, strokeWidth = 1.2f * scale)
    val flag = Path().apply {
        moveTo(top.x, top.y)
        lineTo(top.x + 7f * scale, top.y + 2.5f * scale)
        lineTo(top.x, top.y + 5f * scale)
        close()
    }
    drawPath(flag, GolfColors.Pin)
    drawCircle(Color(0xFF111111), radius = 1.6f * scale, center = base)
}

private fun DrawScope.drawDiamond(center: Offset, radius: Float) {
    val diamond = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius, center.y)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius, center.y)
        close()
    }
    drawPath(diamond, GolfColors.Accent)
    drawPath(diamond, Color.Black, style = Stroke(width = radius / 5.5f))
}

/** A distance label and where it sits on the canvas, in pixels. */
class PlacedLabel(val text: String, val color: Color, val rect: Rect)

fun measurePill(measurer: TextMeasurer, text: String, scale: Float, density: Float, textUnits: Float = PILL_TEXT_UNITS): Size {
    val layout = measurer.measure(text, pillTextStyle(scale, density, textUnits))
    return Size(layout.size.width + 2 * PILL_PADDING_X * scale, layout.size.height + 2 * PILL_PADDING_Y * scale)
}

/** Text sized in screen units (like the rest of the map), converted from pixels to sp. */
private fun pillTextStyle(scale: Float, density: Float, textUnits: Float = PILL_TEXT_UNITS) = TextStyle(fontSize = (textUnits * scale / density).sp, fontWeight = FontWeight.SemiBold)

private const val PILL_TEXT_UNITS = 10f

private const val PILL_PADDING_X = 4f
private const val PILL_PADDING_Y = 1.5f

/** Draws a label as text on a dark rounded background. */
fun DrawScope.drawPill(measurer: TextMeasurer, label: PlacedLabel, scale: Float, density: Float, textUnits: Float = PILL_TEXT_UNITS) {
    val layout = measurer.measure(label.text, pillTextStyle(scale, density, textUnits).copy(color = label.color))
    drawRoundRect(Color.Black.copy(alpha = 0.72f), label.rect.topLeft, label.rect.size, CornerRadius(label.rect.height / 2))
    drawText(layout, topLeft = Offset(label.rect.left + PILL_PADDING_X * scale, label.rect.top + PILL_PADDING_Y * scale))
}
