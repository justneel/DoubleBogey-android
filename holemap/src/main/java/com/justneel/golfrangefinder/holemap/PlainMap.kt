package com.justneel.golfrangefinder.holemap

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import com.justneel.golfrangefinder.shared.scene.HoleScene
import com.justneel.golfrangefinder.shared.scene.ScenePlacement
import com.justneel.golfrangefinder.shared.scene.ScreenPoint
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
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
    /** The ground right beside the fairways and the green: lighter than [land], which fades to [rimOfLand] at the edge. */
    val landNear: Color,
    /** The darker and lighter flecks scattered over the rough, so it isn't one flat color. */
    val textureDark: Color,
    val texturePale: Color,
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
            sea = Color(0xFF0F2A3B), rimOfLand = Color(0xFF3C7D3A), land = Color(0xFF63A852),
            landNear = Color(0xFF7DBB5C), textureDark = Color(0xFF2E6B32), texturePale = Color(0xFF9AD070),
            fairway = Color(0xFF8CC456), fairwayStripe = Color(0xFF9ED065), fairwayEdge = Color(0xFF7AB047),
            fringe = Color(0xFFA6D96A), green = Color(0xFFB4E373), greenEdge = Color(0xFFD7F5A0),
            sand = Color(0xFFEBDDA8), sandEdge = Color(0xFFF8F0CF), water = Color(0xFF2F72C4), waterEdge = Color(0xFF9CCBFF),
        )

        val Dark = PlainMapStyle(
            sea = Color(0xFF0B2239), rimOfLand = Color(0xFF12301A), land = Color(0xFF1A4524),
            landNear = Color(0xFF28602F), textureDark = Color(0xFF0C2A14), texturePale = Color(0xFF3C8446),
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

/** How far the stripes are turned from square to the direction of play, in degrees. Negative turns them counterclockwise, so they rise to the right. */
private const val STRIPE_ANGLE_DEGREES = -33f
private const val FRINGE_METERS = 2f

/** How near the shapes the lightest band reaches, in meters. */
private const val LAND_NEAR_METERS = 3f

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
    drawGround(land, listOf(scene.player.px()), style, metersToPx, scene.placement, offset, zoomedScale)

    fairways.forEach { fairway ->
        drawPath(fairway, style.fairway)
        clipPath(fairway) { drawStripes(scene, scene.teePoint.px(), STRIPE_METERS * metersToPx, style.fairwayStripe) }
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
internal fun DrawScope.drawPlainWalkMap(
    route: Path, holeStart: Path, tee: Offset, teeBoxes: List<Path>, metersToPx: Float, style: PlainMapStyle,
    placement: ScenePlacement, offset: Offset, zoomedScale: Float,
) {
    drawRect(style.sea)
    val land = listOf(route, holeStart) + teeBoxes
    drawGround(land, listOf(tee), style, metersToPx, placement, offset, zoomedScale)
    teeBoxes.forEach { drawPath(it, style.fairway) }
}

/**
 * The land around [shapes] and [points]. Its outline is drawn once, in the rim color, with rounded corners. Over it goes a
 * small image, scaled up with smoothing, that has the rest: the land fades from [PlainMapStyle.rimOfLand] at its edge, through
 * [PlainMapStyle.land], to the lighter [PlainMapStyle.landNear] beside the shapes, with soft patches of darker and
 * lighter grass. The image only shows on the land, so none of it spills onto the sea.
 *
 * It's one small image, from a map of how far each cell is from the shapes, and not many wide strokes, so it's cheap
 * enough for a watch that redraws with every GPS fix.
 *
 * The patches come from smooth noise looked up by place on the course, with a fixed scale, so they stay where they are as
 * the map is panned, zoomed, or turned, and move with the fairway.
 */
private fun DrawScope.drawGround(
    shapes: List<Path>, points: List<Offset>, style: PlainMapStyle, metersToPx: Float,
    placement: ScenePlacement, offset: Offset, zoomedScale: Float,
) {
    val outer = (LAND_MARGIN_METERS + LAND_RIM_METERS) * metersToPx
    drawIntoCanvas { canvas ->
        // On a layer of its own, so the image can be limited to where the land is.
        canvas.saveLayer(Rect(Offset.Zero, size), Paint())
        drawLand(shapes, points, style.rimOfLand, outer)
        if (metersToPx > 0f && zoomedScale > 0f) drawGroundImage(shapes, points, style, metersToPx, placement, offset, zoomedScale)
        canvas.restore()
    }
}

private fun DrawScope.drawGroundImage(
    shapes: List<Path>, points: List<Offset>, style: PlainMapStyle, metersToPx: Float,
    placement: ScenePlacement, offset: Offset, zoomedScale: Float,
) {
    // One pixel of the image for each cell of the screen.
    val cell = max(8, (min(size.width, size.height) / 90f).toInt())
    val columns = ceil(size.width / cell).toInt() + 1
    val rows = ceil(size.height / cell).toInt() + 1

    // Which cells have the shapes in them: the shapes are drawn small, in white, on a clear image.
    val mask = Bitmap.createBitmap(columns, rows, Bitmap.Config.ARGB_8888)
    val maskCanvas = android.graphics.Canvas(mask)
    maskCanvas.scale(1f / cell, 1f / cell)
    val fill = android.graphics.Paint()
    fill.color = android.graphics.Color.WHITE
    fill.style = android.graphics.Paint.Style.FILL_AND_STROKE
    fill.strokeWidth = cell.toFloat()
    fill.isAntiAlias = false
    shapes.forEach { maskCanvas.drawPath(it.asAndroidPath(), fill) }
    points.forEach { maskCanvas.drawCircle(it.x, it.y, cell.toFloat(), fill) }
    val covered = IntArray(columns * rows)
    mask.getPixels(covered, 0, columns, 0, 0, columns, rows)
    mask.recycle()

    // How far each cell is from the nearest shape, in cells, by sweeping the grid twice.
    val far = Float.MAX_VALUE / 4
    val distance = FloatArray(columns * rows) { if (covered[it] != 0) 0f else far }
    val diagonal = 1.4142f
    for (row in 0 until rows) {
        for (column in 0 until columns) {
            val i = row * columns + column
            var d = distance[i]
            if (column > 0) d = min(d, distance[i - 1] + 1f)
            if (row > 0) {
                d = min(d, distance[i - columns] + 1f)
                if (column > 0) d = min(d, distance[i - columns - 1] + diagonal)
                if (column < columns - 1) d = min(d, distance[i - columns + 1] + diagonal)
            }
            distance[i] = d
        }
    }
    for (row in rows - 1 downTo 0) {
        for (column in columns - 1 downTo 0) {
            val i = row * columns + column
            var d = distance[i]
            if (column < columns - 1) d = min(d, distance[i + 1] + 1f)
            if (row < rows - 1) {
                d = min(d, distance[i + columns] + 1f)
                if (column < columns - 1) d = min(d, distance[i + columns + 1] + diagonal)
                if (column > 0) d = min(d, distance[i + columns - 1] + diagonal)
            }
            distance[i] = d
        }
    }

    // Where on the course a point of the screen is, in meters on a fixed grid. The mapping is straight enough across one
    // screen to find from three corners.
    fun world(x: Float, y: Float): Pair<Double, Double> {
        val p = placement.toLatLng(ScreenPoint(((x - offset.x) / zoomedScale).toDouble(), ((y - offset.y) / zoomedScale).toDouble()))
        return p.lon * METERS_PER_LON to p.lat * METERS_PER_DEGREE
    }
    val (u0, v0) = world(0f, 0f)
    val (uRight, vRight) = world(size.width, 0f)
    val (uDown, vDown) = world(0f, size.height)
    val dUdX = (uRight - u0) / size.width
    val dVdX = (vRight - v0) / size.width
    val dUdY = (uDown - u0) / size.height
    val dVdY = (vDown - v0) / size.height

    val outer = (LAND_MARGIN_METERS + LAND_RIM_METERS) * metersToPx
    val inner = LAND_NEAR_METERS * metersToPx
    val pixels = IntArray(columns * rows)
    // Colors as plain numbers, mixed channel by channel: Color's own lerp goes through another color space, which is slow here.
    val rim = style.rimOfLand.toArgb()
    val land = style.land.toArgb()
    val landNear = style.landNear.toArgb()
    val darkGrass = style.textureDark.toArgb()
    val paleGrass = style.texturePale.toArgb()
    for (row in 0 until rows) {
        val cy = (row + 0.5f) * cell
        for (column in 0 until columns) {
            val cx = (column + 0.5f) * cell
            // The fade: lightest within a few meters of the shapes, the rim color at the edge of the land.
            val near = ((outer - distance[row * columns + column] * cell) / (outer - inner)).coerceIn(0f, 1f)
            var color = if (near < 0.5f) mix(rim, land, near * 2f) else mix(land, landNear, (near - 0.5f) * 2f)
            // The patches: big ones, smaller ones inside them, and fine grain.
            val u = u0 + dUdX * cx + dUdY * cy
            val v = v0 + dVdX * cx + dVdY * cy
            val n = 0.40 * valueNoise(u / 20.0, v / 20.0, 1) + 0.35 * valueNoise(u / 7.0, v / 7.0, 2) + 0.25 * valueNoise(u / 2.5, v / 2.5, 3)
            val darkness = DARK_ALPHA * smoothStep(((DARK_BELOW - n) / PATCH_SOFTNESS).toFloat())
            val paleness = PALE_ALPHA * smoothStep(((n - PALE_ABOVE) / PATCH_SOFTNESS).toFloat())
            if (darkness > 0f) color = mix(color, darkGrass, darkness)
            if (paleness > 0f) color = mix(color, paleGrass, paleness)
            pixels[row * columns + column] = color
        }
    }
    val image = Bitmap.createBitmap(pixels, columns, rows, Bitmap.Config.ARGB_8888).asImageBitmap()
    drawImage(image, dstSize = IntSize(columns * cell, rows * cell), filterQuality = FilterQuality.Low, blendMode = BlendMode.SrcAtop)
}

/** A color [t] of the way from [a] to [b], both as opaque ARGB numbers. */
private fun mix(a: Int, b: Int, t: Float): Int {
    val r = ((a shr 16 and 0xFF) + ((b shr 16 and 0xFF) - (a shr 16 and 0xFF)) * t).toInt()
    val g = ((a shr 8 and 0xFF) + ((b shr 8 and 0xFF) - (a shr 8 and 0xFF)) * t).toInt()
    val bl = ((a and 0xFF) + ((b and 0xFF) - (a and 0xFF)) * t).toInt()
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
}

/** Below this noise value the rough darkens, above [PALE_ABOVE] it lightens. Noise is mostly between 0.3 and 0.7. */
private const val DARK_BELOW = 0.45
private const val PALE_ABOVE = 0.56
private const val PATCH_SOFTNESS = 0.30
private const val DARK_ALPHA = 0.30f
private const val PALE_ALPHA = 0.20f

/** Smooth noise between 0 and 1 that varies over about one unit: random values on a grid, blended with a smooth curve. */
private fun valueNoise(x: Double, y: Double, seed: Int): Double {
    val x0 = floor(x)
    val y0 = floor(y)
    val fx = x - x0
    val fy = y - y0
    val sx = fx * fx * (3 - 2 * fx)
    val sy = fy * fy * (3 - 2 * fy)
    val ix = x0.toLong()
    val iy = y0.toLong()
    val top = lattice(ix, iy, seed) * (1 - sx) + lattice(ix + 1, iy, seed) * sx
    val bottom = lattice(ix, iy + 1, seed) * (1 - sx) + lattice(ix + 1, iy + 1, seed) * sx
    return top * (1 - sy) + bottom * sy
}

/** A number from 0 to 1 for a point of the grid, the same each time. */
private fun lattice(x: Long, y: Long, seed: Int): Double {
    var h = x * 374_761_393L + y * 668_265_263L + seed * 2_246_822_519L
    h = (h xor (h shr 13)) * 1_274_126_177L
    return ((h xor (h shr 16)) and 0xFFFFFF) / 16_777_215.0
}

private fun smoothStep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3 - 2 * c)
}

private const val METERS_PER_DEGREE = 111_195.0

/** A fixed length of a degree of longitude, for the texture only. It stays the same wherever the map is, so the patches never shift. */
private const val METERS_PER_LON = 88_000.0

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
 * Alternate bands across the whole canvas, turned [STRIPE_ANGLE_DEGREES] from square to the hole's own direction, lighter and
 * darker like mowing stripes. Call it inside a clip so only the fairway shows them.
 *
 * The bands are fixed to the hole: they start at the tee and follow the line from the tee to the green, not the player
 * (the scene's own line starts at the player, so it isn't used). So they stay on the fairway as the player walks, and as the map is panned, zoomed, or turned.
 */
private fun DrawScope.drawStripes(scene: HoleScene, anchor: Offset, band: Float, color: Color) {
    if (band < 2f) return
    val tee = scene.teePoint
    val green = scene.greenPoint
    val dx = green.x.toFloat() - tee.x.toFloat()
    val dy = green.y.toFloat() - tee.y.toFloat()
    // Zero when the hole points straight up the screen, which is how the map is turned.
    val holeDegrees = if (hypot(dx, dy) < 1e-3f) 0f else Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat()
    val degrees = holeDegrees + STRIPE_ANGLE_DEGREES
    // Where the corners of the screen are in the turned frame the bands are laid out in, to know which bands are in view.
    val radians = Math.toRadians(-degrees.toDouble())
    val cosine = kotlin.math.cos(radians).toFloat()
    val sine = kotlin.math.sin(radians).toFloat()
    val corners = listOf(Offset.Zero, Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height)).map { c ->
        val x = c.x - anchor.x
        val y = c.y - anchor.y
        Offset(anchor.x + x * cosine - y * sine, anchor.y + x * sine + y * cosine)
    }
    val minX = corners.minOf { it.x }
    val maxX = corners.maxOf { it.x }
    val first = floor((corners.minOf { it.y } - anchor.y) / band).toInt()
    val last = ceil((corners.maxOf { it.y } - anchor.y) / band).toInt()
    withTransform({ rotate(degrees, pivot = anchor) }) {
        for (i in first..last) {
            if (i % 2 != 0) continue
            drawRect(color.copy(alpha = 0.55f), topLeft = Offset(minX, anchor.y + i * band), size = Size(maxX - minX, band))
        }
    }
}
