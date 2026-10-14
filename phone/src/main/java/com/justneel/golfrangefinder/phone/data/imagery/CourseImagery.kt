package com.justneel.golfrangefinder.phone.data.imagery

import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.phone.BuildConfig
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.phone.debug.DebugLog
import com.justneel.golfrangefinder.phone.di.ApplicationScope
import com.justneel.golfrangefinder.phone.di.IODispatcher
import com.justneel.golfrangefinder.shared.geo.TileId
import com.justneel.golfrangefinder.shared.imagery.ImageBounds
import com.justneel.golfrangefinder.shared.imagery.ImageryPlan
import com.justneel.golfrangefinder.shared.imagery.MosaicLayout
import com.justneel.golfrangefinder.shared.model.Course
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** The images of a course that are complete, in the order they finished. [courseId] is null when no round is downloading. */
data class ReadyImagery(val courseId: Long?, val refs: List<Int>)

/**
 * The aerial imagery for the round in progress. The phone downloads every tile the round needs when it starts, keeps
 * them on disk so a lost connection doesn't cost the maps, and deletes them when the round ends.
 *
 * An image a hole's map can use only exists once all its tiles are saved. Until then the map draws the hole's shapes
 * on their own, so nothing here is needed to play.
 */
interface CourseImagery {
    /** Which images are complete. It changes each time one finishes, which is when a map can start using it. */
    val ready: StateFlow<ReadyImagery>

    /**
     * Starts downloading the tiles [course] needs, the holes in [holeOrder] first, and returns at once. Tiles already
     * saved aren't fetched again, so it's safe to call it again for the same round. Tiles of other courses are deleted.
     * With aerial images off in Settings it downloads nothing, and no image is ever ready.
     */
    fun begin(course: Course, holeOrder: List<Int>)

    /** The image for a hole, or [com.justneel.golfrangefinder.shared.imagery.OVERVIEW_IMAGERY_REF] for the whole course. Null until its tiles are saved. */
    suspend fun image(courseId: Long, ref: Int): HoleImagery?

    /** The same image as JPEG bytes, for the watch. */
    suspend fun encoded(courseId: Long, ref: Int): StoredImagery?

    /**
     * Downloads the tiles of one hole's wide image ([ImageryPlan.replayLayout]), for a replay of a round that is over, and returns the image. Null when
     * aerial images are off in Settings, or a tile couldn't be fetched. It doesn't touch the round in progress.
     */
    suspend fun downloadHole(courseId: Long, ref: Int): HoleImagery? = null

    /** Deletes the tiles [downloadHole] saved. A round in progress on the same course keeps its own. */
    suspend fun discardDownloads(courseId: Long) = Unit

    /** Stops downloading and deletes the course's tiles. In a debug build with "Keep the last course's map tiles" on, they stay. */
    suspend fun end(courseId: Long)
}

@Singleton
class TileCourseImagery @Inject constructor(
    private val courseRepository: CourseRepository,
    private val store: CourseTileStore,
    private val source: TileSource,
    private val appSettings: AppSettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : CourseImagery {

    private val readyFlow = MutableStateFlow(ReadyImagery(null, emptyList()))
    override val ready: StateFlow<ReadyImagery> = readyFlow

    private var job: Job? = null

    /** Tiles the source has no imagery for. They're left dark rather than fetched again. */
    private val missingAtSource = mutableSetOf<TileId>()

    @Synchronized
    override fun begin(course: Course, holeOrder: List<Int>) {
        job?.cancel()
        readyFlow.value = ReadyImagery(course.osmId, emptyList())
        job = scope.launch(ioDispatcher) {
            // With aerial images off in Settings, nothing is fetched, and the maps are drawn from the hole's shapes.
            if (!appSettings.settings.first().aerialImagery) {
                DebugLog.log("Tiles") { "aerial imagery is off in Settings: no tiles for course ${course.osmId}" }
                return@launch
            }
            // A round's tiles don't outlive it, so any left from another course are from a round that never ended.
            store.courseIds().filter { it != course.osmId }.forEach { store.delete(it) }
            synchronized(missingAtSource) { missingAtSource.clear() }
            download(course.osmId, ImageryPlan.imagesInOrder(course, holeOrder))
        }
    }

    /**
     * Saves the tiles of each image in turn and marks the image ready. A tile that can't be fetched, because the
     * connection is down, is tried again after a pause until it arrives or the round ends.
     */
    private suspend fun download(courseId: Long, images: List<Pair<Int, List<TileId>>>) {
        DebugLog.log("Tiles") { "downloading ${images.sumOf { it.second.size }} tiles for course $courseId in ${images.size} images" }
        var pending = images
        val gate = Semaphore(PARALLEL_FETCHES)
        while (pending.isNotEmpty()) {
            val stillPending = mutableListOf<Pair<Int, List<TileId>>>()
            for ((ref, tiles) in pending) {
                coroutineScope {
                    tiles.filterNot { isSaved(courseId, it) }.map { tile -> async { gate.withPermit { fetch(courseId, tile) } } }.awaitAll()
                }
                if (tiles.all { isSaved(courseId, it) }) {
                    readyFlow.value = readyFlow.value.let { it.copy(refs = it.refs + ref) }
                } else {
                    stillPending += ref to tiles
                }
            }
            pending = stillPending
            if (pending.isNotEmpty()) {
                DebugLog.log("Tiles") { "${pending.size} images still waiting for tiles, trying again in ${RETRY_PAUSE_MS / 1000} s" }
                delay(RETRY_PAUSE_MS)
            }
        }
        DebugLog.log("Tiles") { "all tiles saved for course $courseId" }
    }

    private fun isSaved(courseId: Long, tile: TileId) = store.has(courseId, tile) || synchronized(missingAtSource) { tile in missingAtSource }

    private suspend fun fetch(courseId: Long, tile: TileId) {
        for (pause in RETRY_DELAYS_MS + null) {
            try {
                val bytes = source.fetch(tile)
                if (bytes == null) synchronized(missingAtSource) { missingAtSource += tile } else store.write(courseId, tile, bytes)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (pause == null) return
                delay(pause)
            }
        }
    }

    override suspend fun image(courseId: Long, ref: Int): HoleImagery? = withContext(ioDispatcher) {
        if (!appSettings.settings.first().aerialImagery) return@withContext null
        val course = courseRepository.get(courseId) ?: return@withContext null
        val layout = ImageryPlan.layout(course, ref) ?: return@withContext null
        build(courseId, layout)
    }

    /** The image [layout] describes, once all its tiles are saved. */
    private fun build(courseId: Long, layout: MosaicLayout): HoleImagery? {
        if (!layout.tiles.all { isSaved(courseId, it) }) return null
        return runCatching { TileMosaics.build(layout) { store.read(courseId, it) } }.getOrNull()
    }

    override suspend fun downloadHole(courseId: Long, ref: Int): HoleImagery? = withContext(ioDispatcher) {
        if (!appSettings.settings.first().aerialImagery) return@withContext null
        val course = courseRepository.get(courseId) ?: return@withContext null
        val hole = course.holes.firstOrNull { it.ref == ref } ?: return@withContext null
        val layout = ImageryPlan.replayLayout(hole)
        val gate = Semaphore(PARALLEL_FETCHES)
        coroutineScope {
            layout.tiles.filterNot { isSaved(courseId, it) }.map { tile -> async { gate.withPermit { fetch(courseId, tile) } } }.awaitAll()
        }
        build(courseId, layout)
    }

    override suspend fun discardDownloads(courseId: Long) {
        if (readyFlow.value.courseId == courseId) return
        val keep = BuildConfig.DEBUG && appSettings.settings.first().keepCourseTiles
        if (!keep) withContext(ioDispatcher) { store.delete(courseId) }
    }

    override suspend fun encoded(courseId: Long, ref: Int): StoredImagery? = withContext(ioDispatcher) {
        val image = image(courseId, ref) ?: return@withContext null
        val boundsJson = Json.encodeToString(ImageBounds.serializer(), image.bounds)
        StoredImagery(TileMosaics.encode(image), image.bounds, boundsJson)
    }

    override suspend fun end(courseId: Long) {
        synchronized(this) {
            job?.cancel()
            job = null
            readyFlow.value = ReadyImagery(null, emptyList())
        }
        val keep = BuildConfig.DEBUG && appSettings.settings.first().keepCourseTiles
        DebugLog.log("Tiles") { "round over: ${if (keep) "keeping" else "deleting"} the tiles of course $courseId" }
        if (!keep) withContext(ioDispatcher) { store.delete(courseId) }
    }

    private companion object {
        const val PARALLEL_FETCHES = 6
        val RETRY_DELAYS_MS = listOf(300L, 1_000L, 3_000L)
        const val RETRY_PAUSE_MS = 30_000L
    }
}
