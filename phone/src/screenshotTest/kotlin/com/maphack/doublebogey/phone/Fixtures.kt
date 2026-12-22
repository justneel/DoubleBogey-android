package com.maphack.doublebogey.phone

import androidx.compose.runtime.Composable
import com.maphack.doublebogey.phone.coursedetail.CourseDetail
import com.maphack.doublebogey.phone.coursedetail.TeeChoice
import com.maphack.doublebogey.phone.coursedetail.HoleRow
import com.maphack.doublebogey.phone.ui.theme.DoubleBogeyTheme
import com.maphack.doublebogey.shared.model.Course
import com.maphack.doublebogey.shared.model.CourseCoverage
import com.maphack.doublebogey.shared.model.CourseJson
import com.maphack.doublebogey.shared.model.Hole
import com.maphack.doublebogey.shared.club.Club
import com.maphack.doublebogey.shared.club.ClubBag
import kotlinx.serialization.json.Json
import com.maphack.doublebogey.shared.exercise.ExerciseSummary
import com.maphack.doublebogey.shared.exercise.HeartRateSample
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.imagery.ImageryPlan
import com.maphack.doublebogey.shared.round.HoleScore
import com.maphack.doublebogey.shared.round.Round
import com.maphack.doublebogey.shared.round.RoundJson
import com.maphack.doublebogey.holemap.HoleImagery
import com.maphack.doublebogey.phone.data.imagery.TileMosaics
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlin.math.roundToInt

/** The phone the previews draw on. */
const val PHONE = "id:pixel_7"

/**
 * Sample data for the previews: Franklin Canyon Golf Course and the round played there on 13 October 2026, as the phone
 * saved them. They live in `fixtures/franklin-canyon` at the top of the repository. The aerial tiles aren't in the
 * repository: without them in its `tiles` folder, the previews draw the maps from the course's shapes.
 */
object Fixtures {
    /** Gradle runs the screenshot tests from the module's folder. */
    private val dir = File("../fixtures/franklin-canyon")

    val course: Course by lazy { CourseJson.decode(File(dir, "course.json").readText()) }

    /** The round, with every shot's club, rating, and where it was hit. */
    val round: Round by lazy { RoundJson.decode(File(dir, "round.json").readText()) }

    /** The clubs in the bag on the day. */
    val bag: ClubBag by lazy { Json { ignoreUnknownKeys = true }.decodeFromString(ClubBag.serializer(), File(dir, "bag.json").readText()) }

    /** The club with this id, from the bag first. */
    fun club(id: String): Club? = bag.find(id) ?: ClubBag.Default.find(id)

    /** What the watch measured over the round. The round wasn't recorded as exercise, so these numbers are made up to look like a 4 hour round. */
    val exercise = ExerciseSummary(
        roundId = round.id, startedAtMs = round.startedAtMs, endedAtMs = round.finishedAtMs ?: round.startedAtMs,
        heartRates = listOf(HeartRateSample(round.startedAtMs, 88), HeartRateSample(round.startedAtMs + 60_000L, 104), HeartRateSample(round.startedAtMs + 120_000L, 131)),
        caloriesKcal = 742.0, steps = 14_906L, distanceMeters = 9_980.0,
    )

    fun hole(ref: Int): Hole = course.holes.first { it.ref == ref }

    /** The saved score of hole [ref]. */
    fun score(ref: Int): HoleScore = round.holes.first { it.holeRef == ref }

    /** Where the player stood for shot [stroke] of hole [ref], one-based. */
    fun shotFrom(ref: Int, stroke: Int): LatLng = score(ref).shots[stroke - 1].from

    /** The scorecard's par of hole [ref]. */
    fun par(ref: Int): Int = hole(ref).par ?: 4

    private val imageryCache = HashMap<Int, HoleImagery?>()

    /** The aerial image of hole [ref], or of the whole course for [OVERVIEW_IMAGERY_REF], cut from the saved tiles the way the phone does. Null when a tile is missing. */
    fun imagery(ref: Int): HoleImagery? = imageryCache.getOrPut(ref) {
        val layout = ImageryPlan.layout(course, ref) ?: return@getOrPut null
        val files = layout.tiles.associateWith { File(dir, "tiles/${it.z}/${it.x}/${it.y}.jpg") }
        if (files.values.any { !it.exists() }) return@getOrPut null
        TileMosaics.build(layout) { tile -> files[tile]?.readBytes() }
    }

    /** What the course detail screen shows for [course], built the way the view model builds it. */
    val courseDetailWithTees: CourseDetail by lazy {
        courseDetail.copy(
            tees = course.scorecard!!.tees.map { TeeChoice(it.id, it.name, it.gender, it.totalYards, it.par) },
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
    DoubleBogeyTheme(darkTheme = darkTheme) { content() }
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

/** The aerial image of hole [holeRef] of the sample course. */
fun sampleImagery(holeRef: Int): HoleImagery? = Fixtures.imagery(holeRef)
