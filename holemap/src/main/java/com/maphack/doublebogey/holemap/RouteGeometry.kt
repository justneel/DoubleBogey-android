package com.maphack.doublebogey.holemap

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.hypot

/** The way to walk as a line: through every point, in order. */
internal fun List<Offset>.toLinePath(): Path = Path().apply {
    forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
}

/**
 * The point [fraction] (0 to 1) of the way along this line, by length. A dot that travels the way to walk uses it, so it goes round a
 * bend and keeps one speed along the whole walk.
 */
internal fun List<Offset>.pointAlong(fraction: Float): Offset {
    if (size < 2) return firstOrNull() ?: Offset.Zero
    val lengths = zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }
    var remaining = lengths.sum() * fraction.coerceIn(0f, 1f)
    for ((i, length) in lengths.withIndex()) {
        if (remaining <= length || i == lengths.lastIndex) {
            val t = if (length == 0f) 0f else (remaining / length).coerceIn(0f, 1f)
            return Offset(this[i].x + (this[i + 1].x - this[i].x) * t, this[i].y + (this[i + 1].y - this[i].y) * t)
        }
        remaining -= length
    }
    return last()
}
