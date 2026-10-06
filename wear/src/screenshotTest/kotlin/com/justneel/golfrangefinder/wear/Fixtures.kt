package com.justneel.golfrangefinder.wear

import androidx.compose.runtime.Composable
import androidx.wear.compose.material3.AppScaffold
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.shared.imagery.ImageryPlan
import kotlin.random.Random
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.geo.Geo
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.CourseJson
import com.justneel.golfrangefinder.shared.model.Hole
import com.justneel.golfrangefinder.wear.round.ClubOption
import com.justneel.golfrangefinder.wear.ui.theme.GolfRangefinderTheme
import java.io.File

/** The watch the previews draw on: a large round screen, like the Wear_Round emulator. */
const val ROUND_WATCH = "id:wearos_large_round"

/** Sample data for the previews: the course that ships with the watch app, and a made-up aerial image. */
object Fixtures {
    /** Gradle runs the screenshot tests from the module's folder. */
    private val assets = File("src/main/assets")

    val course: Course by lazy { CourseJson.decode(File(assets, "courses/buchanan-fields.json").readText()) }

    /**
     * A made-up aerial image of one hole: mottled green with dark blobs for trees, over the area a real image covers.
     * It stands in for the real thing, which comes from the phone's tiles and isn't kept in the repository.
     */
    fun imagery(holeRef: Int): HoleImagery {
        val bounds = ImageryPlan.holeLayout(hole(holeRef)).bounds
        val width = 600
        val height = (width.toDouble() * bounds.height / bounds.width).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF3F6B34.toInt())
        val random = Random(holeRef)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(900) {
            paint.color = listOf(0xFF4F7F3E, 0xFF35602D, 0xFF5E8F49, 0xFF7C8F5A, 0xFF24441F)[random.nextInt(5)].toInt()
            canvas.drawCircle(random.nextFloat() * width, random.nextFloat() * height, 4f + random.nextFloat() * 22f, paint)
        }
        return HoleImagery(bitmap.asImageBitmap(), bounds.copy(width = width, height = height))
    }

    fun hole(ref: Int): Hole = course.holes.first { it.ref == ref }

    /** A spot [fraction] of the way along the hole from the tee to the green. */
    fun along(hole: Hole, fraction: Double): LatLng = hole.pointAlong(Geo.polylineLengthMeters(hole.line) * fraction)

    val clubs: List<ClubOption> = ClubBag.Default.clubs.map { ClubOption(it.id, it.name, it.shortName) }
}

/** Draws [content] the way the app does: with the theme and the scaffold the screens expect. */
@Composable
fun WatchPreview(content: @Composable () -> Unit) {
    GolfRangefinderTheme {
        AppScaffold(timeText = {}) { content() }
    }
}

/**
 * An instance of a view model class without running its constructor. A preview draws a screen from a state and never
 * calls the view model, so it only needs something to hold in the screen's constructor.
 */
inline fun <reified T : Any> unused(): T = allocateWithoutConstructor(T::class.java)

fun <T> allocateWithoutConstructor(type: Class<T>): T {
    // Reflection, because the compiler hides sun.misc.Unsafe from code that targets Android.
    val unsafeClass = Class.forName("sun.misc.Unsafe")
    val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
    @Suppress("UNCHECKED_CAST")
    return unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, type) as T
}
