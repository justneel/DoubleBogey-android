package com.justneel.golfrangefinder.holemap

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import com.justneel.golfrangefinder.shared.scene.HoleScene
import com.justneel.golfrangefinder.shared.scene.ScreenPoint
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * The colors of the map drawn from shapes alone, which is what the screen shows when there are no aerial tiles: the
 * course as land on a blue background, with striped fairways and bright greens. [Bright] is for the phone and [Dark]
 * for the watch, whose screen is dark to save the battery.
 */
class PlainMapStyle(
    val sea: Color,
    val rimOfLand: Color,
    val land: Color,
    val fairway: Color,
    val fairwayStripe: Color,
    val fairwayEdge: Color,
    val fringe: Color,
    val green: Color,
    val greenEdge: Color,
    val sand: Color,
    val sandEdge: Color,
    val water: Color,
    val waterEdge: Color,
) {
    companion object {
        val Bright = PlainMapStyle(
            sea = Color(0xFF4FA3EC), rimOfLand = Color(0xFF3C7D3A), land = Color(0xFF63A852),
            fairway = Color(0xFF8CC456), fairwayStripe = Color(0xFF9ED065), fairwayEdge = Color(0xFF7AB047),
            fringe = Color(0xFFA6D96A), green = Color(0xFFB4E373), greenEdge = Color(0xFFD7F5A0),
            sand = Color(0xFFEBDDA8), sandEdge = Color(0xFFF8F0CF), water = Color(0xFF2F72C4), waterEdge = Color(0xFF9CCBFF),
        )

        val Dark = PlainMapStyle(
            sea = Color(0xFF0B2239), rimOfLand = Color(0xFF12301A), land = Color(0xFF1A4524),
            fairway = GolfColors.Fairway, fairwayStripe = Color(0xFF3A7D43), fairwayEdge = GolfColors.FairwayEdge,
            fringe = Color(0xFF3E8F4A), green = GolfColors.Green, greenEdge = GolfColors.GreenEdge,
            sand = Color(0xFFD9C788), sandEdge = GolfColors.SandEdge, water = GolfColors.Water, waterEdge = GolfColors.WaterEdge,
        )
    }
}

/** How far the land reaches past the hole's features, and the darker rim around it. */
private const val LAND_MARGIN_METERS = 30f
private const val LAND_RIM_METERS = 4f

/** The width of a mowing stripe on a fairway, and of the fringe around a green. */
private const val STRIPE_METERS = 5f
private const val FRINGE_METERS = 2f

/**
 * Draws the hole from its shapes alone: land around the fairways, the line of play and the green, on a blue
 * background, with the fairways striped the way a mower leaves them. [scale] sizes the lines. [zoomedScale] and
 * [offset] place the shapes. [walkTo] is where the player is walking to, when they aren't on the hole yet: land runs there too.
 */
internal fun DrawScope.drawPlainMap(scene: HoleScene, scale: Float, zoomedScale: Float, offset: Offset, style: PlainMapStyle, walkTo: Offset? = null) {
    fun ScreenPoint.px() = Offset(offset.x + x.toFloat() * zoomedScale, offset.y + y.toFloat() * zoomedScale)
    fun List<ScreenPoint>.path() = map { it.px() }.smoothClosedPath()
    val metersToPx = scene.placement.unitsPerMeter.toFloat() * zoomedScale

    val linePath = Path().apply { scene.line.forEachIndexed { i, p -> if (i == 0) moveTo(p.px().x, p.px().y) else lineTo(p.px().x, p.px().y) } }
    val fairways = scene.fairways.map { it.path() }
    val green = scene.green?.path()
    val bunkers = scene.bunkers.map { it.outline.path() }
    val water = scene.water.map { it.outline.path() }

    drawRect(style.sea)
    val walk = walkTo?.let { to -> Path().apply { moveTo(scene.player.px().x, scene.player.px().y); lineTo(to.x, to.y) } }
    val land = listOf(linePath) + fairways + water + bunkers + listOfNotNull(green, walk)
    drawLand(land, listOf(scene.player.px()), style.rimOfLand, (LAND_MARGIN_METERS + LAND_RIM_METERS) * metersToPx)
    drawLand(land, listOf(scene.player.px()), style.land, LAND_MARGIN_METERS * metersToPx)

    fairways.forEach { fairway ->
        drawPath(fairway, style.fairway)
        clipPath(fairway) { drawStripes(scene, scene.player.px(), STRIPE_METERS * metersToPx, style.fairwayStripe) }
        drawPath(fairway, style.fairwayEdge, style = Stroke(width = 1.2f * scale, join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
    water.forEach {
        drawPath(it, style.water)
        drawPath(it, style.waterEdge, style = Stroke(width = scale, join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
    green?.let {
        drawPath(it, style.fringe)
        drawPath(it, style.fringe, style = Stroke(width = 2 * FRINGE_METERS * metersToPx, join = StrokeJoin.Round, cap = StrokeCap.Round))
        drawPath(it, style.green)
        drawPath(it, style.greenEdge, style = Stroke(width = 1.4f * scale, join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
    bunkers.forEach {
        drawPath(it, style.sand)
        drawPath(it, style.sandEdge, style = Stroke(width = 1.4f * scale, join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
}

/**
 * Draws the ground for the walk to a tee: land along the way to walk, around the tee, and along where the next hole starts.
 * [route] is the way to walk, and [holeStart] the first part of the next hole. [tee] and [teeBoxes] are the spot and its boxes.
 */
internal fun DrawScope.drawPlainWalkMap(route: Path, holeStart: Path, tee: Offset, teeBoxes: List<Path>, metersToPx: Float, style: PlainMapStyle) {
    drawRect(style.sea)
    val land = listOf(route, holeStart) + teeBoxes
    drawLand(land, listOf(tee), style.rimOfLand, (LAND_MARGIN_METERS + LAND_RIM_METERS) * metersToPx)
    drawLand(land, listOf(tee), style.land, LAND_MARGIN_METERS * metersToPx)
    teeBoxes.forEach { drawPath(it, style.fairway) }
}

/** Fills the ground within [margin] pixels of [shapes] and [points], with rounded corners. */
private fun DrawScope.drawLand(shapes: List<Path>, points: List<Offset>, color: Color, margin: Float) {
    val stroke = Stroke(width = 2 * margin, join = StrokeJoin.Round, cap = StrokeCap.Round)
    shapes.forEach {
        drawPath(it, color, style = stroke)
        drawPath(it, color)
    }
    points.forEach { drawCircle(color, radius = margin, center = it) }
}

/**
 * Alternate bands across the whole canvas, square to the direction of play, lighter and darker like mowing stripes.
 * Call it inside a clip so only the fairway shows them.
 */
private fun DrawScope.drawStripes(scene: HoleScene, player: Offset, band: Float, color: Color) {
    if (band < 2f) return
    val aim = scene.aim
    val towards = (aim ?: scene.line.lastOrNull()) ?: return
    val dx = towards.x.toFloat() - scene.player.x.toFloat()
    val dy = towards.y.toFloat() - scene.player.y.toFloat()
    // Zero when the hole points straight up the screen, which is how the map is turned.
    val degrees = if (hypot(dx, dy) < 1e-3f) 0f else Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat()
    val reach = hypot(size.width, size.height)
    val count = ceil(reach / band).toInt() + 1
    withTransform({ rotate(degrees, pivot = player) }) {
        for (i in -count..count step 2) {
            drawRect(color.copy(alpha = 0.55f), topLeft = Offset(player.x - reach, player.y + i * band), size = Size(2 * reach, band))
        }
    }
}
