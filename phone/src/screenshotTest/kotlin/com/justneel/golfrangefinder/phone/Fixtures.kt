package com.justneel.golfrangefinder.phone

import androidx.compose.runtime.Composable
import com.justneel.golfrangefinder.phone.coursedetail.CourseDetail
import com.justneel.golfrangefinder.phone.coursedetail.TeeChoice
import com.justneel.golfrangefinder.phone.coursedetail.HoleRow
import com.justneel.golfrangefinder.phone.ui.theme.GolfRangefinderTheme
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.CourseCoverage
import com.justneel.golfrangefinder.shared.model.CourseJson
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

/** The aerial image of one hole of the sample course. The phone app doesn't bundle it, so the previews read the watch app's copy. */
fun sampleImagery(holeRef: Int): com.justneel.golfrangefinder.holemap.HoleImagery =
    com.justneel.golfrangefinder.holemap.HoleImagery.decode(
        File("../wear/src/main/assets/imagery/${Fixtures.course.osmId}/$holeRef.jpg").readBytes(),
        File("../wear/src/main/assets/imagery/${Fixtures.course.osmId}/$holeRef.json").readText(),
    )!!
