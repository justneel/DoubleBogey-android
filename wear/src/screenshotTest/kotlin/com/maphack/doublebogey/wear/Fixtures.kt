package com.maphack.doublebogey.wear

import androidx.compose.runtime.Composable
import androidx.wear.compose.material3.AppScaffold
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import com.maphack.doublebogey.holemap.HoleImagery
import com.maphack.doublebogey.shared.imagery.ImageryPlan
import com.maphack.doublebogey.shared.imagery.OVERVIEW_IMAGERY_REF
import com.maphack.doublebogey.shared.round.HoleScore
import com.maphack.doublebogey.shared.round.Round
import com.maphack.doublebogey.shared.round.RoundJson
import kotlinx.serialization.json.Json
import com.maphack.doublebogey.shared.exercise.ExerciseSummary
import com.maphack.doublebogey.shared.exercise.HeartRateSample
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.geo.Geo
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.model.Course
import com.maphack.doublebogey.shared.model.CourseJson
import com.maphack.doublebogey.shared.model.Hole
import com.maphack.doublebogey.wear.round.ClubOption
import com.maphack.doublebogey.wear.ui.theme.DoubleBogeyTheme
import java.io.File

/** The watch the previews draw on: a large round screen, like the Wear_Round emulator. */
const val ROUND_WATCH = "id:wearos_large_round"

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

    /** What the watch measured over the round. The round wasn't recorded as exercise, so these numbers are made up to look like a 4 hour round. */
    val exercise = ExerciseSummary(
        roundId = round.id, startedAtMs = round.startedAtMs, endedAtMs = round.finishedAtMs ?: round.startedAtMs,
        heartRates = listOf(HeartRateSample(round.startedAtMs, 88), HeartRateSample(round.startedAtMs + 60_000L, 104), HeartRateSample(round.startedAtMs + 120_000L, 131)),
        caloriesKcal = 742.0, steps = 14_906L, distanceMeters = 9_980.0,
    )

    /** The saved score of hole [ref]. */
    fun score(ref: Int): HoleScore = round.holes.first { it.holeRef == ref }

    /** Where the player stood for shot [stroke] of hole [ref], one-based. */
    fun shotFrom(ref: Int, stroke: Int): LatLng = score(ref).shots[stroke - 1].from

    private val imageryCache = HashMap<Int, HoleImagery?>()

    /**
     * The aerial image of hole [ref], or of the whole course for [OVERVIEW_IMAGERY_REF], cut from the tiles the phone saved.
     * Null when a tile is missing.
     */
    fun imagery(ref: Int): HoleImagery? = imageryCache.getOrPut(ref) {
        val layout = checkNotNull(ImageryPlan.layout(course, ref)) { "No image $ref" }
        val files = layout.tiles.associateWith { File(dir, "tiles/${it.z}/${it.x}/${it.y}.jpg") }
        if (files.values.any { !it.exists() }) return@getOrPut null
        val bitmap = Bitmap.createBitmap(layout.bounds.width, layout.bounds.height, Bitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)
        files.forEach { (tile, file) ->
            val (left, top) = layout.originOf(tile)
            val bytes = file.readBytes()
            canvas.drawBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.size), left.toFloat(), top.toFloat(), null)
        }
        HoleImagery(bitmap.asImageBitmap(), layout.bounds)
    }

    fun hole(ref: Int): Hole = course.holes.first { it.ref == ref }

    /** A spot [meters] from the pin of [hole], back toward the tee. */
    fun nearPin(hole: Hole, meters: Double): LatLng {
        val pin = hole.pin ?: hole.line.last()
        return Geo.destination(pin, Geo.bearingDegrees(pin, hole.tee), meters)
    }

    /** Whole yards from [from] to the pin of [hole]. */
    fun yardsToPin(hole: Hole, from: LatLng): Int = Geo.distanceYards(from, hole.pin ?: hole.line.last()).toInt()

    /** A spot [fraction] of the way along the hole from the tee to the green. */
    fun along(hole: Hole, fraction: Double): LatLng = hole.pointAlong(Geo.polylineLengthMeters(hole.line) * fraction)

    val clubs: List<ClubOption> = bag.clubs.map { ClubOption(it.id, it.name, it.shortName) }
}

/** Draws [content] the way the app does: with the theme and the scaffold the screens expect. */
@Composable
fun WatchPreview(content: @Composable () -> Unit) {
    DoubleBogeyTheme {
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
