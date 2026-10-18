package com.maphack.doublebogey.holemap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.abs
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import kotlin.math.hypot
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.maphack.doublebogey.shared.geo.DistanceUnit
import com.maphack.doublebogey.shared.scene.MapView
import com.maphack.doublebogey.shared.scene.ScreenPoint
import com.maphack.doublebogey.shared.scene.HoleScene
import kotlin.math.roundToInt

/** A tapped spot on the map, with the distances to it. [target] and [aim] are points of the scene. */
class MapMeasure(
    val target: ScreenPoint,
    /** The pin, or the center of the green when the pin isn't known. Null when the hole has no green. */
    val aim: ScreenPoint?,
    val yardsFromPlayer: Int,
    val yardsToAim: Int?,
)

/**
 * The way to walk to a spot, such as the next tee: a line from the player to it, with a dot that travels along it. [to]
 * is a point of the scene.
 */
class MapRoute(val to: ScreenPoint, val yards: Int)

/**
 * A shot already taken, drawn where it was hit. [at] is a point of the scene. [dot] is the color of the dot at the spot,
 * or null for the standard one. [distance] is how far the shot went, such as "134yd" (the caller formats it), shown beside the club in smaller type.
 */
class ShotMarker(val at: ScreenPoint, val label: String, val selected: Boolean = false, val dot: Color? = null, val distance: String? = null)

/**
 * The touch handling of [HoleMap], for a screen that draws the map in one place and takes the touches in another: pinch to
 * zoom, drag to move, tap, press and hold, and dragging the [measure] target. The parameters are those of [HoleMap].
 */
@Composable
fun Modifier.holeMapGestures(
    scene: HoleScene,
    view: MapView,
    onViewChange: ((MapView) -> Unit)? = null,
    onTap: ((ScreenPoint) -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    onTargetDrag: ((ScreenPoint) -> Unit)? = null,
    measure: MapMeasure? = null,
    allowZoom: Boolean = true,
    allowPan: Boolean = true,
    panWithHoldOnly: Boolean = false,
): Modifier {
    val currentView by rememberUpdatedState(view)
    val currentScene by rememberUpdatedState(scene)
    val currentOnViewChange by rememberUpdatedState(onViewChange)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentMeasure by rememberUpdatedState(measure)
    val currentOnTargetDrag by rememberUpdatedState(onTargetDrag)
    return this
        .then(
            if (onViewChange == null) Modifier else Modifier.pointerInput(scene, allowZoom, allowPan) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var holdPans = false
                    var zoomProduct = 1f
                    var totalPan = Offset.Zero
                    var engaged = false
                    // A finger on a watch moves a little before the hold time is up, and the player starts the drag a bit early, so
                    // a finger that is still down when the hold time passes is a hold, however far it has drifted.
                    var holdDecided = false
                    do {
                        val event = awaitPointerEvent()
                        val canceled = event.changes.any { it.isConsumed }
                        if (!canceled) {
                            val zoomChange = if (allowZoom) event.calculateZoom() else 1f
                            val pan = if (allowPan) event.calculatePan() else Offset.Zero
                            val twoFingers = event.changes.count { it.pressed } > 1
                            if (!holdDecided) {
                                if (event.changes.first().uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) {
                                    holdDecided = true
                                    holdPans = true
                                }
                            }
                            // Once the fingers have moved past the touch slop, the gesture is a pinch or a drag, and not a tap.
                            if (!engaged) {
                                zoomProduct *= zoomChange
                                totalPan += pan
                                val zoomMotion = abs(1 - zoomProduct) * event.calculateCentroidSize(useCurrent = false)
                                if (zoomMotion > viewConfiguration.touchSlop || totalPan.getDistance() > viewConfiguration.touchSlop) {
                                    engaged = true
                                }
                            }
                            // A quick drag with one finger is left to the page swipe around the map, even when the map is zoomed in.
                            val moves = twoFingers || !panWithHoldOnly || holdPans
                            if (engaged && moves && (zoomChange != 1f || pan != Offset.Zero)) {
                                val anchor = MapFrame(Size(size.width.toFloat(), size.height.toFloat()), currentScene, currentView).anchor
                                val centroid = event.calculateCentroid(useCurrent = false)
                                currentOnViewChange?.invoke(
                                    currentView.transformed(
                                        centroid.x.toDouble(), centroid.y.toDouble(), pan.x.toDouble(), pan.y.toDouble(),
                                        zoomChange.toDouble(), anchor.x.toDouble(), anchor.y.toDouble(), size.width.toDouble(), size.height.toDouble(),
                                    ),
                                )
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (!canceled && event.changes.any { it.pressed })
                }
            },
        )
        .then(
            if (onTap == null && onLongPress == null) Modifier else Modifier.pointerInput(scene) {
                detectTapGestures(
                    onLongPress = { currentOnLongPress?.invoke() },
                    onTap = { tap ->
                        val frame = MapFrame(Size(size.width.toFloat(), size.height.toFloat()), currentScene, currentView)
                        currentOnTap?.invoke(frame.scenePoint(tap))
                    },
                )
            },
        )
        // Last, so it's first to see a touch: a press on the target and a drag from it move the target, and nothing else reacts.
        .then(
            if (onTargetDrag == null) Modifier else Modifier.pointerInput(scene) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val target = currentMeasure?.target ?: return@awaitEachGesture
                    val frame = MapFrame(Size(size.width.toFloat(), size.height.toFloat()), currentScene, currentView)
                    val targetPixel = Offset(
                        frame.zoomedOffset.x + target.x.toFloat() * frame.zoomedScale,
                        frame.zoomedOffset.y + target.y.toFloat() * frame.zoomedScale,
                    )
                    if ((down.position - targetPixel).getDistance() > TARGET_GRAB_UNITS * frame.scale) return@awaitEachGesture
                    var dragging = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUp()) {
                            // A drag that ends here isn't a tap, so the tap that would take the target away is held back.
                            if (dragging) change.consume()
                            break
                        }
                        if (!dragging && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) dragging = true
                        if (dragging) {
                            change.consume()
                            currentOnTargetDrag?.invoke(frame.scenePoint(change.position))
                        }
                    }
                }
            },
        )
}

/**
 * Draws a [HoleScene]: the hole from the player's position, with distance labels.
 *
 * The phone lets the player move around the map. [view] is how far it's zoomed and moved, and [onViewChange] is called
 * as the player pinches and drags. [onTap] gets the tapped point of the scene, and [onLongPress] is called when the map is pressed and held. Pressing on the [measure] target and
 * dragging moves it: [onTargetDrag] gets the point of the scene under the finger as it moves, and the map doesn't pan. [measure] draws a line from the player
 * to a tapped spot and on to the green, fading with [measureAlpha], and [shots] marks where the shots were hit, joined
 * by a faint trail that ends at the ball once the player has said where the last shot landed. Labels and lines keep their size as the map
 * zooms, and the map zooms around the player. [backdrop] is an image of the whole course drawn under [imagery]. [route]
 * draws the way to walk to a spot, with a dot at [routeProgress] (0 to 1) of the way, read as it's drawn so the dot can
 * move without redrawing the screen around it. Without [showDistances], the labels on the hole's features are left off.
 * With [straightLine], a straight line runs from the player to the pin or the middle of the green, and a hole that
 * bends well away from it gets a second line through its bends, with the length of each leg, in place of the mapped line
 * of play. [fairwayMarginMeters] lights that much more ground around the fairways and the green, so the rough beside them
 * isn't dark. [offFairwayLight], from 0 to 1, lights up the ground around the player and along the way to the green, for a
 * player off the fairway, whom the usual bright areas leave in the dark. Without [imagery], the map is drawn from the hole's shapes in [plainStyle]. [dimming] is how dim the imagery is outside the hole's own features: 1 is usual and 0 is none. The watch passes
 * none of these.
 */
@Composable
fun HoleMap(
    scene: HoleScene,
    imagery: HoleImagery? = null,
    modifier: Modifier = Modifier.fillMaxSize(),
    view: MapView = MapView(),
    onViewChange: ((MapView) -> Unit)? = null,
    onTap: ((ScreenPoint) -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    onTargetDrag: ((ScreenPoint) -> Unit)? = null,
    measure: MapMeasure? = null,
    measureAlpha: Float = 1f,
    shots: List<ShotMarker> = emptyList(),
    /** Where the player said the last shot ended, before putting, or null. It's marked like a shot, and the trail ends there. */
    ball: ScreenPoint? = null,
    backdrop: HoleImagery? = null,
    route: MapRoute? = null,
    routeProgress: () -> Float = { 0f },
    showDistances: Boolean = true,
    straightLine: Boolean = false,
    /** False to leave off the dashed line of play, such as when a replay shows each shot's own flight. */
    showLineOfPlay: Boolean = true,
    dimming: Float = 1f,
    offFairwayLight: Float = 0f,
    fairwayMarginMeters: Float = 0f,
    plainStyle: PlainMapStyle = PlainMapStyle.Bright,
    /** Draws the player as a green navigation arrow pointing up, which is the way they face while the map turns with them, in place of the position dot. */
    playerArrow: Boolean = false,
    /** False to leave the player off the map, such as when it replays a round and only the ball moves. */
    showPlayer: Boolean = true,
    /**
     * True to leave a quick drag with one finger to whatever the map sits in, such as the watch's page swipe. A finger that
     * has been pressed for a moment before it moves drags the map, and so does any drag once the map is zoomed in. A pinch always works.
     */
    panWithHoldOnly: Boolean = false,
    /** The unit of the distance labels. The scene's distances are in yards. */
    unit: DistanceUnit = DistanceUnit.Yards,
    /** False to ignore a pinch. */
    allowZoom: Boolean = true,
    /** False to ignore a drag, so the map keeps its place and any drag is left to whatever the map sits in. */
    allowPan: Boolean = true,
) {
    val textMeasurer = rememberTextMeasurer()
    val gestures = modifier.holeMapGestures(
        scene, view, onViewChange, onTap, onLongPress, onTargetDrag, measure, allowZoom, allowPan, panWithHoldOnly,
    )
    Canvas(gestures) {
        // The scene is laid out in a rectangle of scene.width by scene.height units. Scale it to fit the canvas and center it.
        // Sizes (labels, line widths) use [scale]. Positions and the imagery use the zoomed scale and offset.
        val frame = MapFrame(size, scene, view)
        val scale = frame.scale
        val zScale = frame.zoomedScale
        val zOffset = frame.zoomedOffset
        fun ScreenPoint.px() = Offset(zOffset.x + x.toFloat() * zScale, zOffset.y + y.toFloat() * zScale)
        fun List<ScreenPoint>.path() = map { it.px() }.smoothClosedPath()

        if (imagery != null) {
            drawAerialMap(scene, imagery, zScale, zOffset, backdrop, dimming, offFairwayLight, fairwayMarginMeters)
        } else {
            drawPlainMap(scene, scale, zScale, zOffset, plainStyle, walkTo = route?.to?.px())
        }

        // Line of play. The phone draws a straight line to the green, and a route around a dogleg if there is one.
        val dashes = PathEffect.dashPathEffect(floatArrayOf(3f * scale, 3f * scale))
        val aimPoint = scene.aim
        if (!showLineOfPlay) {
            // Nothing: the shots draw their own paths.
        } else if (straightLine && aimPoint != null) {
            val aim = aimPoint.px()
            drawLine(Color.White.copy(alpha = 0.8f), scene.player.px(), aim, strokeWidth = 1.3f * scale, cap = StrokeCap.Round, pathEffect = dashes)
            scene.doglegRoute?.let { r ->
                r.points.zipWithNext().forEach { (a, b) ->
                    drawLine(GolfColors.Accent.copy(alpha = 0.9f), a.px(), b.px(), strokeWidth = 1.6f * scale, cap = StrokeCap.Round)
                }
            }
        } else {
            val line = Path().apply {
                scene.line.forEachIndexed { i, p -> if (i == 0) moveTo(p.px().x, p.px().y) else lineTo(p.px().x, p.px().y) }
            }
            drawPath(
                line,
                Color.White.copy(alpha = 0.75f),
                style = Stroke(width = 1.2f * scale, join = StrokeJoin.Round, pathEffect = dashes),
            )
        }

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
            if (near > 0) place(unit.number(near), color, Offset(x, bottom.y), below = true)
            if (showFar && far != near && far > 0) place(unit.number(far), color, Offset(x, top.y), below = false)
        }

        if (showDistances) scene.green?.let { green ->
            scene.greenDistances?.let { d -> placeFeature(green, d.frontYards.roundToInt(), d.backYards.roundToInt(), Color.White) }
        }
        // A bunker beside the green is already covered by the green's own distances, and its labels would crowd them.
        // A hazard beside or behind the player, such as a bunker next to the tee, has no distances either. One far ahead and off to the side still does.
        if (showDistances) scene.bunkers.filterNot { it.nearGreen || it.outsideForwardView }.forEach { placeFeature(it.outline, it.frontYards, it.carryYards, GolfColors.SandEdge, showFar = !it.pastGreenFront) }
        // A hazard that runs past the front of the green doesn't have to be carried, so only its near distance shows.
        if (showDistances) scene.water.filterNot { it.outsideForwardView }.forEach { placeFeature(it.outline, it.frontYards, it.carryYards, Color(0xFF9CCBFF), showFar = !it.pastGreenFront) }
        if (showDistances && straightLine) {
            // The length of each leg of the route around a dogleg, beside the leg, and a diamond at each bend.
            scene.doglegRoute?.let { r ->
                r.points.drop(1).dropLast(1).forEach { drawDiamond(it.px(), 4.5f * scale) }
                r.points.zipWithNext().forEachIndexed { i, (a, b) ->
                    val from = a.px()
                    val to = b.px()
                    place(unit.number(r.legYards[i]), GolfColors.Accent, Offset((from.x + to.x) / 2, (from.y + to.y) / 2), below = false)
                }
            }
        } else if (showDistances) scene.doglegs.forEach { dogleg ->
            val p = dogleg.point.px()
            drawDiamond(p, 4.5f * scale)
            val right = dogleg.point.x >= scene.player.x
            val size = measurePill(textMeasurer, unit.number(dogleg.yardsFromPlayer), scale, density)
            val center = Offset(p.x + (if (right) 1 else -1) * (size.width / 2 + 7f * scale), p.y)
            labels += PlacedLabel(unit.number(dogleg.yardsFromPlayer), GolfColors.Accent, Rect(Offset(center.x - size.width / 2, center.y - size.height / 2), size))
        }
        labels.forEach { drawPill(textMeasurer, it, scale, density) }

        // The way to walk: a solid line to the spot, and a dot that travels along it, over and over.
        route?.let { r ->
            val from = scene.player.px()
            val to = r.to.px()
            drawLine(GolfColors.Accent, from, to, strokeWidth = 2.2f * scale, cap = StrokeCap.Round)
            drawCircle(Color.Black.copy(alpha = 0.55f), radius = 8f * scale, center = to)
            drawCircle(GolfColors.Accent, radius = 8f * scale, center = to, style = Stroke(2f * scale))
            drawCircle(GolfColors.Accent, radius = 3.2f * scale, center = to)
            val label = unit.number(r.yards)
            val pill = measurePill(textMeasurer, label, scale, density, textUnits = 13f)
            val right = to.x < size.width / 2
            val center = Offset(to.x + (if (right) 1 else -1) * (pill.width / 2 + 11f * scale), to.y)
            drawPill(
                textMeasurer,
                PlacedLabel(label, GolfColors.Accent, Rect(Offset(center.x - pill.width / 2, center.y - pill.height / 2), pill)),
                scale, density, textUnits = 13f,
            )
            val t = routeProgress().coerceIn(0f, 1f)
            val dot = Offset(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)
            drawCircle(Color.Black.copy(alpha = 0.35f), radius = 6.5f * scale, center = dot)
            drawCircle(Color.White, radius = 4.6f * scale, center = dot)
            drawCircle(GolfColors.Accent, radius = 4.6f * scale, center = dot, style = Stroke(1.8f * scale))
        }

        // Each shot is drawn as flight: a thin shadow on the ground from where it was hit to where it landed, and the
        // ball's path as an arc that rises off the ground toward the top of the screen and comes back down.
        // The trail ends at the ball only when the player has said where the last shot ended. Until then the landing
        // isn't known (the player may still be walking to it), so the last shot has no line.
        val trail = shots.map { it.at.px() } + listOfNotNull(ball?.px())
        trail.zipWithNext().forEach { (a, b) ->
            val dx = b.x - a.x
            val dy = b.y - a.y
            val length = hypot(dx, dy)
            if (length < 1f) return@forEach
            drawLine(Color.Black.copy(alpha = 0.35f), a, b, strokeWidth = 1.3f * scale, cap = StrokeCap.Round)
            // The arc always bows to the right of the way the ball travels, so a run of shots keeps one look, and it can be
            // told apart from the straight shadow on the ground.
            val nx = -dy / length
            val ny = dx / length
            val yards = length / zScale / scene.placement.unitsPerMeter.toFloat() * YARDS_PER_METER
            val arc = Path().apply {
                moveTo(a.x, a.y)
                if (yards > LONG_SHOT_YARDS) {
                    // A long shot's flight climbs in a straight line to the top of its flight two thirds of the way along,
                    // then curves down onto where it landed. The top is rounded off: the straight climb stops short of the
                    // apex, a curve with the apex as its corner takes over, and the drop is a gentle curve that carries on in
                    // the direction the rounding leaves it.
                    val peak = (length * 0.16f).coerceAtMost(48f * scale)
                    val apex = Offset(a.x + dx * APEX_ALONG + nx * peak, a.y + dy * APEX_ALONG + ny * peak)
                    val climbEnd = Offset(a.x + (apex.x - a.x) * CLIMB_STRAIGHT_FRACTION, a.y + (apex.y - a.y) * CLIMB_STRAIGHT_FRACTION)
                    val dropStart = Offset(apex.x + (b.x - apex.x) * DROP_ROUNDING_FRACTION, apex.y + (b.y - apex.y) * DROP_ROUNDING_FRACTION)
                    val dropControl = Offset(dropStart.x + (dropStart.x - apex.x) * 0.3f, dropStart.y + (dropStart.y - apex.y) * 0.3f)
                    lineTo(climbEnd.x, climbEnd.y)
                    quadraticTo(apex.x, apex.y, dropStart.x, dropStart.y)
                    quadraticTo(dropControl.x, dropControl.y, b.x, b.y)
                } else {
                    // A short shot is one smooth arc.
                    val peak = (length * 0.12f).coerceAtMost(40f * scale)
                    quadraticTo((a.x + b.x) / 2 + nx * peak * 2f, (a.y + b.y) / 2 + ny * peak * 2f, b.x, b.y)
                }
            }
            drawPath(arc, Color.White.copy(alpha = 0.92f), style = Stroke(1.1f * scale, cap = StrokeCap.Round))
        }

        // Shots already taken, where they were hit, with the club.
        shots.forEach { shot ->
            val p = shot.at.px()
            if (shot.selected) drawCircle(GolfColors.Accent, radius = 8f * scale, center = p, style = Stroke(2f * scale))
            drawCircle(GolfColors.ShotRing, radius = 4.6f * scale, center = p, style = Stroke(1.1f * scale))
            drawCircle(shot.dot ?: GolfColors.Accent, radius = 2.2f * scale, center = p)
            if (shot.distance == null) {
                val pill = measurePill(textMeasurer, shot.label, scale, density, textUnits = 10f)
                val center = Offset(p.x + 7.5f * scale + pill.width / 2, p.y)
                drawPill(textMeasurer, PlacedLabel(shot.label, Color.White, Rect(Offset(center.x - pill.width / 2, center.y - pill.height / 2), pill)), scale, density)
            } else {
                // The club, then how far the shot went in smaller type: "Dr 134yd".
                val text = buildAnnotatedString {
                    append(shot.label)
                    withStyle(SpanStyle(fontSize = (7.5f * scale / density).sp, color = Color.White.copy(alpha = 0.78f))) { append(" ${shot.distance}") }
                }
                val layout = textMeasurer.measure(text, TextStyle(fontSize = (10f * scale / density).sp, fontWeight = FontWeight.SemiBold, color = Color.White))
                val size = Size(layout.size.width + 2 * PILL_PADDING_X * scale, layout.size.height + 2 * PILL_PADDING_Y * scale)
                val topLeft = Offset(p.x + 7.5f * scale, p.y - size.height / 2)
                drawRoundRect(Color.Black.copy(alpha = 0.72f), topLeft, size, CornerRadius(size.height / 2))
                drawText(layout, topLeft = Offset(topLeft.x + PILL_PADDING_X * scale, topLeft.y + PILL_PADDING_Y * scale))
            }
        }

        // Where the last shot ended, before the putts: a white dot, with no ring around it.
        ball?.let { b -> drawCircle(Color.White, radius = 2.6f * scale, center = b.px()) }

        // A spot the player tapped: a line from the player to it and on to the green, with the distance of each part.
        measure?.let { m ->
            // Everything of the measurement fades together, so it's drawn into a layer with the fade as its opacity.
            val fade = measureAlpha.coerceIn(0f, 1f)
            if (fade < 1f) drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = fade }) }
            val from = scene.player.px()
            val target = m.target.px()
            val aim = m.aim?.px()
            val line = Color.White.copy(alpha = 0.92f)
            drawLine(line, from, target, strokeWidth = 1.2f * scale, cap = StrokeCap.Round)
            if (aim != null) {
                drawLine(
                    line, target, aim, strokeWidth = 1.2f * scale, cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * scale, 3f * scale)),
                )
            }
            fun pill(text: String, a: Offset, b: Offset) {
                val size = measurePill(textMeasurer, text, scale, density, textUnits = 12f)
                val middle = Offset((a.x + b.x) / 2, (a.y + b.y) / 2)
                // Beside the line, on whichever side has room, and clear of the labels already placed.
                val gap = size.width / 2 + 6f * scale
                val step = size.height + 2f * scale
                val candidates = listOf(
                    Offset(middle.x - gap, middle.y), Offset(middle.x + gap, middle.y),
                    Offset(middle.x - gap, middle.y - step), Offset(middle.x + gap, middle.y - step),
                    Offset(middle.x - gap, middle.y + step), Offset(middle.x + gap, middle.y + step),
                )
                fun rect(c: Offset) = Rect(Offset(c.x - size.width / 2, c.y - size.height / 2), size)
                // The target itself is in the way too, which a short leg's pill would otherwise sit on.
                val targetArea = Rect(Offset(target.x - 11f * scale, target.y - 11f * scale), Size(22f * scale, 22f * scale))
                val center = candidates.firstOrNull { c ->
                    val r = rect(c)
                    r.left >= 0f && r.right <= this.size.width && labels.none { it.rect.overlaps(r) } && !targetArea.overlaps(r)
                } ?: candidates.first()
                drawPill(textMeasurer, PlacedLabel(text, Color.White, rect(center)), scale, density, textUnits = 12f)
            }
            pill(unit.number(m.yardsFromPlayer), from, target)
            if (aim != null && m.yardsToAim != null) pill(unit.number(m.yardsToAim), target, aim)
            drawCircle(Color.Black.copy(alpha = 0.4f), radius = 8f * scale, center = target)
            drawCircle(Color.White, radius = 8f * scale, center = target, style = Stroke(1.8f * scale))
            drawCircle(Color.White, radius = 1.8f * scale, center = target)
            if (fade < 1f) drawIntoCanvas { it.restore() }
        }

        // The player: a halo for GPS uncertainty, then the position dot.
        val player = scene.player.px()
        if (!showPlayer) return@Canvas
        drawCircle(GolfColors.Player.copy(alpha = 0.28f), radius = scene.accuracyRadius.toFloat() * zScale, center = player)
        if (playerArrow) {
            // Like a navigation app: a filled arrow with a notch at the back, pointing up, with a white edge and a shadow.
            val arrow = Path().apply {
                moveTo(player.x, player.y - 11f * scale)
                lineTo(player.x + 8f * scale, player.y + 9f * scale)
                lineTo(player.x, player.y + 4.5f * scale)
                lineTo(player.x - 8f * scale, player.y + 9f * scale)
                close()
            }
            drawPath(arrow, Color.Black.copy(alpha = 0.35f), style = Stroke(5.5f * scale, join = StrokeJoin.Round))
            drawPath(arrow, Color.White, style = Stroke(4f * scale, join = StrokeJoin.Round))
            drawPath(arrow, GolfColors.Navigation)
        } else {
            drawCircle(Color.White, radius = 4.5f * scale, center = player)
            drawCircle(Color(0xFF2F7BD6), radius = 4.5f * scale, center = player, style = Stroke(2f * scale))
        }
    }
}

/**
 * How a scene is placed on a canvas of [size]: laid out to fit and centered, then zoomed and moved by [view]. Zooming
 * turns around the player's spot.
 */
private class MapFrame(val size: Size, scene: HoleScene, view: MapView) {
    val scale = minOf(size.width / scene.width.toFloat(), size.height / scene.height.toFloat())
    private val offset = Offset((size.width - scene.width.toFloat() * scale) / 2f, (size.height - scene.height.toFloat() * scale) / 2f)
    private val zoom = view.zoom.toFloat()

    /** The player's spot before zooming. The map zooms around it, so a zoomed-in map keeps the player in the same place as they walk. */
    val anchor = Offset(offset.x + scene.player.x.toFloat() * scale, offset.y + scene.player.y.toFloat() * scale)
    val zoomedScale = scale * zoom
    val zoomedOffset = Offset(
        anchor.x + (offset.x - anchor.x) * zoom + view.panX.toFloat(),
        anchor.y + (offset.y - anchor.y) * zoom + view.panY.toFloat(),
    )

    /** The point of the scene under [pixel] of the canvas. */
    fun scenePoint(pixel: Offset) = ScreenPoint(((pixel.x - zoomedOffset.x) / zoomedScale).toDouble(), ((pixel.y - zoomedOffset.y) / zoomedScale).toDouble())
}

/**
 * Draws aerial imagery across the whole screen, dimmed. The hole's own features (fairway, green, bunkers,
 * water) are cut out of the dimming, so the area the player is working with stands out.
 */
private fun DrawScope.drawAerialMap(scene: HoleScene, imagery: HoleImagery, scale: Float, offset: Offset, backdrop: HoleImagery?, dimming: Float, offFairwayLight: Float, fairwayMarginMeters: Float) {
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
    // The fairways and the green, with a margin of lit ground around them, drawn as a thick outline.
    val marginWidth = 2f * fairwayMarginMeters * (scene.placement.unitsPerMeter * scale).toFloat()
    val margin = if (marginWidth > 0f) {
        (scene.fairways + listOfNotNull(scene.green)).map { it.path() }.takeIf { it.isNotEmpty() }?.reduce { a, b -> Path.combine(PathOperation.Union, a, b) }
    } else {
        null
    }

    drawImageryBackdrop(scene.placement, imagery, scale, offset, backdrop, dimming) { edge ->
        // A thin fairway would leave a sliver of bright imagery, so the line of play gets a corridor of at
        // least MIN_HIGHLIGHT_WIDTH_UNITS. It's drawn with the same soft edge as the features.
        val corridor = MIN_HIGHLIGHT_WIDTH_UNITS * scale
        listOf(1f to 0.3f, 0.66f to 0.3f, 0.33f to 0.4f).forEach { (fraction, alpha) ->
            val color = Color.White.copy(alpha = alpha)
            highlight?.let { drawPath(it, color, style = Stroke(width = edge * fraction, join = StrokeJoin.Round)) }
            margin?.let { drawPath(it, color, style = Stroke(width = marginWidth + edge * fraction, join = StrokeJoin.Round)) }
            drawPath(line, color, style = Stroke(width = corridor + edge * fraction, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        highlight?.let { drawPath(it, Color.White) }
        margin?.let { drawPath(it, Color.White, style = Stroke(width = marginWidth, join = StrokeJoin.Round)) }
        drawPath(line, Color.White, style = Stroke(width = corridor, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // A player off the fairway is standing in the dark, so the ground around them and the way to the green are lit too.
        val light = offFairwayLight.coerceIn(0f, 1f)
        if (light > 0.01f) {
            val player = scene.player.px()
            val aim = scene.aim?.px()
            val pixelsPerMeter = (scene.placement.unitsPerMeter * scale).toFloat()
            // The light fades out smoothly from its middle, with no edge. It's a stack of circles, each fading from full
            // brightness near the middle to nothing at the rim, along the way from the player to the green.
            fun glow(center: Offset, meters: Float) {
                val radius = meters * pixelsPerMeter * light
                if (radius < 1f) return
                drawCircle(
                    Brush.radialGradient(
                        0f to Color.White, 0.5f to Color.White, 0.68f to Color.White.copy(alpha = 0.7f),
                        0.84f to Color.White.copy(alpha = 0.25f), 1f to Color.Transparent,
                        center = center, radius = radius,
                    ),
                    radius = radius, center = center,
                )
            }
            glow(player, OFF_FAIRWAY_RADIUS_METERS)
            if (aim != null) {
                val length = hypot(aim.x - player.x, aim.y - player.y)
                val step = (OFF_FAIRWAY_STRIP_METERS * pixelsPerMeter * light / 3f).coerceAtLeast(1f)
                val count = (length / step).toInt()
                for (i in 1..count) {
                    val t = i * step / length
                    glow(Offset(player.x + (aim.x - player.x) * t, player.y + (aim.y - player.y) * t), OFF_FAIRWAY_STRIP_METERS)
                }
                glow(aim, OFF_FAIRWAY_STRIP_METERS)
            }
        }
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

/** For a player off the fairway: how far the lit ground reaches around the player, and how wide the lit strip toward the green is. */
private const val OFF_FAIRWAY_RADIUS_METERS = 70f
private const val OFF_FAIRWAY_STRIP_METERS = 55f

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

/** How close to the measuring target a press has to be to grab it, in scene units: a good deal more than the marker's size. */
private const val TARGET_GRAB_UNITS = 14f

/** A distance label and where it sits on the canvas, in pixels. */
class PlacedLabel(val text: String, val color: Color, val rect: Rect)

fun measurePill(measurer: TextMeasurer, text: String, scale: Float, density: Float, textUnits: Float = PILL_TEXT_UNITS): Size {
    val layout = measurer.measure(text, pillTextStyle(scale, density, textUnits))
    return Size(layout.size.width + 2 * PILL_PADDING_X * scale, layout.size.height + 2 * PILL_PADDING_Y * scale)
}

/** Text sized in screen units (like the rest of the map), converted from pixels to sp. */
private fun pillTextStyle(scale: Float, density: Float, textUnits: Float = PILL_TEXT_UNITS) = TextStyle(fontSize = (textUnits * scale / density).sp, fontWeight = FontWeight.SemiBold)

/** How far along a shot the ball is at the top of its flight, as a fraction of the way from where it was hit to where it landed. */
private const val APEX_ALONG = 2f / 3f

/** Shots longer than this fly the straight-then-curving path, and shorter ones a smooth arc. */
private const val LONG_SHOT_YARDS = 100f
private const val YARDS_PER_METER = 1.09361f

/** How much of the climb to the top of a flight is straight, and how far down the drop the rounding at the top reaches. */
private const val CLIMB_STRAIGHT_FRACTION = 0.7f
private const val DROP_ROUNDING_FRACTION = 0.3f

private const val PILL_TEXT_UNITS = 10f

private const val PILL_PADDING_X = 4f
private const val PILL_PADDING_Y = 1.5f

/** Draws a label as text on a dark rounded background. */
fun DrawScope.drawPill(measurer: TextMeasurer, label: PlacedLabel, scale: Float, density: Float, textUnits: Float = PILL_TEXT_UNITS) {
    val layout = measurer.measure(label.text, pillTextStyle(scale, density, textUnits).copy(color = label.color))
    drawRoundRect(Color.Black.copy(alpha = 0.72f), label.rect.topLeft, label.rect.size, CornerRadius(label.rect.height / 2))
    drawText(layout, topLeft = Offset(label.rect.left + PILL_PADDING_X * scale, label.rect.top + PILL_PADDING_Y * scale))
}
