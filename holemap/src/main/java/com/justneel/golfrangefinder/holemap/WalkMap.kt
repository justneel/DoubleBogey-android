package com.justneel.golfrangefinder.holemap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.rememberTextMeasurer
import com.justneel.golfrangefinder.shared.geo.DistanceUnit
import com.justneel.golfrangefinder.shared.scene.ScreenPoint
import com.justneel.golfrangefinder.shared.scene.WalkScene

/**
 * The map for walking to the next tee: the player, the tee (highlighted, with its tee boxes if the course maps
 * them), a dashed route between them, and the distance.
 */
@Composable
fun WalkMap(
    scene: WalkScene,
    imagery: HoleImagery?,
    modifier: Modifier = Modifier.fillMaxSize(),
    backdrop: HoleImagery? = null,
    routeProgress: () -> Float = { 0f },
    dimming: Float = WALK_DIMMING,
    plainStyle: PlainMapStyle = PlainMapStyle.Bright,
    /** The unit of the distance label. The scene's distance is in yards. */
    unit: DistanceUnit = DistanceUnit.Yards,
) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier) {
        // The scene is laid out in a rectangle of scene.width by scene.height units. Scale it to fit the canvas and center it.
        val scale = minOf(size.width / scene.width.toFloat(), size.height / scene.height.toFloat())
        val offset = Offset((size.width - scene.width.toFloat() * scale) / 2f, (size.height - scene.height.toFloat() * scale) / 2f)
        fun ScreenPoint.px() = Offset(offset.x + x.toFloat() * scale, offset.y + y.toFloat() * scale)
        fun List<ScreenPoint>.polyline() = Path().apply {
            forEachIndexed { i, p -> if (i == 0) moveTo(p.px().x, p.px().y) else lineTo(p.px().x, p.px().y) }
        }

        val player = scene.player.px()
        val tee = scene.tee.px()
        val route = Path().apply { moveTo(player.x, player.y); lineTo(tee.x, tee.y) }
        val boxes = scene.teeBoxes.map { box -> box.map { it.px() }.smoothClosedPath() }
        val unitsPerMeter = scene.placement.unitsPerMeter

        if (imagery != null) {
            drawImageryBackdrop(scene.placement, imagery, scale, offset, backdrop, dimming) { edge ->
                // Bright: a disc around the tee, the tee boxes, and a corridor along the route.
                val discRadius = (TEE_AREA_RADIUS_METERS * unitsPerMeter).toFloat().coerceAtLeast(MIN_TEE_AREA_UNITS) * scale
                val corridor = ROUTE_CORRIDOR_UNITS * scale
                listOf(1f to 0.3f, 0.66f to 0.3f, 0.33f to 0.4f).forEach { (fraction, alpha) ->
                    val color = Color.White.copy(alpha = alpha)
                    drawCircle(color, radius = discRadius + edge * fraction / 2, center = tee)
                    drawPath(route, color, style = Stroke(width = corridor + edge * fraction, cap = StrokeCap.Round))
                    boxes.forEach { drawPath(it, color, style = Stroke(width = edge * fraction, join = StrokeJoin.Round)) }
                }
                drawCircle(Color.White, radius = discRadius, center = tee)
                drawPath(route, Color.White, style = Stroke(width = corridor, cap = StrokeCap.Round))
                boxes.forEach { drawPath(it, Color.White) }
            }
        } else {
            drawPlainWalkMap(route, scene.holeStart.polyline(), tee, boxes, (unitsPerMeter * scale).toFloat(), plainStyle, scene.placement, offset, scale)
        }

        // Where the next hole goes from the tee.
        drawPath(
            scene.holeStart.polyline(),
            Color.White.copy(alpha = 0.7f),
            style = Stroke(width = 1.2f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * scale, 3f * scale))),
        )
        // The way to walk: a solid line, and a dot that travels along it, over and over.
        drawPath(route, GolfColors.Accent, style = Stroke(width = 2.2f * scale, cap = StrokeCap.Round))
        val t = routeProgress().coerceIn(0f, 1f)
        val dot = Offset(player.x + (tee.x - player.x) * t, player.y + (tee.y - player.y) * t)

        // The tee boxes, when the course maps them. Without them, the tee marker alone shows the spot.
        boxes.forEach {
            drawPath(it, GolfColors.Accent.copy(alpha = 0.28f))
            drawPath(it, GolfColors.Accent, style = Stroke(width = 1.6f * scale, join = StrokeJoin.Round))
        }
        drawCircle(Color.Black.copy(alpha = 0.55f), radius = 8f * scale, center = tee)
        drawCircle(GolfColors.Accent, radius = 8f * scale, center = tee, style = Stroke(2f * scale))
        drawCircle(GolfColors.Accent, radius = 3.2f * scale, center = tee)

        // The distance, beside the tee.
        val label = unit.number(scene.yardsToTee)
        val pill = measurePill(textMeasurer, label, scale, density, textUnits = 13f)
        val right = tee.x < size.width / 2
        val center = Offset(tee.x + (if (right) 1 else -1) * (pill.width / 2 + 11f * scale), tee.y)
        drawPill(
            textMeasurer,
            PlacedLabel(label, GolfColors.Accent, Rect(Offset(center.x - pill.width / 2, center.y - pill.height / 2), pill)),
            scale, density, textUnits = 13f,
        )

        // The way the player faces. With a compass, the map turns with the player, so this always points up.
        if (scene.turnDegrees != null) {
            val reach = 30f * scale
            val spread = reach * 0.36f
            val cone = Path().apply {
                moveTo(player.x, player.y)
                lineTo(player.x - spread, player.y - reach)
                lineTo(player.x + spread, player.y - reach)
                close()
            }
            drawPath(cone, GolfColors.Player.copy(alpha = 0.32f))
        }

        drawCircle(Color.Black.copy(alpha = 0.35f), radius = 6.5f * scale, center = dot)
        drawCircle(Color.White, radius = 4.6f * scale, center = dot)
        drawCircle(GolfColors.Accent, radius = 4.6f * scale, center = dot, style = Stroke(1.8f * scale))

        // The player, with the GPS uncertainty around them.
        drawCircle(GolfColors.Player.copy(alpha = 0.28f), radius = scene.accuracyRadius.toFloat() * scale, center = player)
        drawCircle(Color.White, radius = 4.5f * scale, center = player)
        drawCircle(Color(0xFF2F7BD6), radius = 4.5f * scale, center = player, style = Stroke(2f * scale))
    }
}

/** How dim the map is while walking to a tee: almost not at all, because the way may not be a straight line. */
private const val WALK_DIMMING = 0.1f

/** The bright area around the tee. */
private const val TEE_AREA_RADIUS_METERS = 18.0
private const val MIN_TEE_AREA_UNITS = 16f

/** The bright corridor along the route. */
private const val ROUTE_CORRIDOR_UNITS = 30f
