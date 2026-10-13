package com.justneel.golfrangefinder.phone

import androidx.compose.runtime.Composable
import com.justneel.golfrangefinder.phone.coursedetail.CourseDetail
import com.justneel.golfrangefinder.phone.coursedetail.TeeChoice
import com.justneel.golfrangefinder.phone.coursedetail.HoleRow
import com.justneel.golfrangefinder.phone.ui.theme.GolfRangefinderTheme
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.CourseCoverage
import com.justneel.golfrangefinder.shared.model.CourseJson
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlin.math.roundToInt

/** The phone the previews draw on. */
const val PHONE = "id:pixel_7"

/** Sample data for the previews: the course that ships with the phone app. */
object Fixtures {
    /** Gradle runs the screenshot tests from the module's folder. */
    val course: Course by lazy { CourseJson.decode(File("src/screenshotTest/fixtures/buchanan-fields.json").readText()) }

    /** What the course detail screen shows for [course], built the way the view model builds it. */
    val courseDetailWithTees: CourseDetail by lazy {
        courseDetail.copy(
            tees = listOf(
                TeeChoice("black", "Black", null, 6914, 72),
                TeeChoice("blue", "Blue", null, 6513, 72),
                TeeChoice("white", "White", null, 6052, 72),
                TeeChoice("maroon", "Maroon", "w", 4872, 71),
            ),
        )
    }

    val courseDetail: CourseDetail by lazy {
        CourseDetail(
            name = course.name ?: "Unnamed course",
            holes = course.holes.map {
                HoleRow(
                    ref = it.ref, yards = it.lengthYards.roundToInt(), hasGreen = it.green != null, hasPin = it.pin != null,
                    hasFairway = it.fairways.isNotEmpty(), bunkers = it.bunkers.size, water = it.water.size, bends = it.doglegs().size,
                )
            },
            coverage = CourseCoverage.analyze(course),
        )
    }
}

/** Draws [content] with the app's theme. */
@Composable
fun PhonePreview(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    GolfRangefinderTheme(darkTheme = darkTheme) { content() }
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

/**
 * A made-up aerial image of one hole of the sample course: soft mown grass, over the area a real
 * image covers. The real ones come from the phone's tiles and aren't kept in the repository.
 */
fun sampleImagery(holeRef: Int): com.justneel.golfrangefinder.holemap.HoleImagery {
    val bounds = com.justneel.golfrangefinder.shared.imagery.ImageryPlan.holeLayout(Fixtures.course.holes.first { it.ref == holeRef }).bounds
    val width = 600
    val height = (width.toDouble() * bounds.height / bounds.width).toInt().coerceAtLeast(1)
    val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(0xFF4A7A3A.toInt())
    val random = kotlin.random.Random(holeRef)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    // Broad, soft patches of lighter and darker turf, with no edges, like mown grass seen from above.
    repeat(70) {
        val radius = 40f + random.nextFloat() * 90f
        val x = random.nextFloat() * width
        val y = random.nextFloat() * height
        val tone = if (random.nextBoolean()) 0xFF6E9A4C.toInt() else 0xFF2F5A2A.toInt()
        paint.shader = android.graphics.RadialGradient(x, y, radius, (tone and 0x00FFFFFF) or 0x40000000, tone and 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, radius, paint)
    }
    paint.shader = null
    // Fine, faint flecks for the grain of the grass.
    repeat(5000) {
        paint.color = listOf(0x206E9A4C, 0x20357030, 0x18A0BF78)[random.nextInt(3)]
        canvas.drawCircle(random.nextFloat() * width, random.nextFloat() * height, 0.8f + random.nextFloat() * 1.8f, paint)
    }
    return com.justneel.golfrangefinder.holemap.HoleImagery(bitmap.asImageBitmap(), bounds.copy(width = width, height = height))
}
