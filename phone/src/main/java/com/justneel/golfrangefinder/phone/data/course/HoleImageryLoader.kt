package com.justneel.golfrangefinder.phone.data.course

import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.phone.data.imagery.CourseImagery
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.shared.imagery.OVERVIEW_IMAGERY_REF
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** The aerial image of a hole, ready to draw. */
interface HoleImageryLoader {
    /** The image of one hole, or null if the phone doesn't have its tiles (yet). */
    suspend fun forHole(courseId: Long, holeRef: Int): HoleImagery?

    /** The image of the whole course, or null if the phone doesn't have its tiles (yet). */
    suspend fun overview(courseId: Long): HoleImagery?

    /** The wide image of a hole for a replay of a finished round, which reaches well past the hole. It downloads the tiles if the phone doesn't have them. */
    suspend fun downloadHole(courseId: Long, holeRef: Int): HoleImagery? = forHole(courseId, holeRef)

    /** Deletes what [downloadHole] saved, once the replay is closed. */
    suspend fun discardDownloads(courseId: Long) = Unit

    /** Emits each time more imagery becomes available, which is when a map that had none can ask again. */
    val updates: Flow<Unit> get() = emptyFlow()
}

/**
 * Builds the images from the saved tiles. A hole image is a few million pixels, so only the most recent few are kept:
 * the hole being viewed and its neighbors. An image that isn't there yet isn't remembered, so it's found once its
 * tiles arrive.
 */
@Singleton
class DecodingHoleImageryLoader @Inject constructor(
    private val courseImagery: CourseImagery,
    private val appSettings: AppSettingsRepository,
) : HoleImageryLoader {

    private val cache = object : LinkedHashMap<String, HoleImagery>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HoleImagery>) = size > CACHE_SIZE
    }

    override val updates: Flow<Unit> = courseImagery.ready.map { }

    override suspend fun forHole(courseId: Long, holeRef: Int): HoleImagery? {
        // The decoded images stay in the cache while the setting is off, so they come back at once when it's turned on.
        if (!appSettings.settings.first().aerialImagery) return null
        val key = "$courseId/$holeRef"
        synchronized(cache) { cache[key]?.let { return it } }
        val built = courseImagery.image(courseId, holeRef) ?: return null
        synchronized(cache) { cache[key] = built }
        return built
    }

    override suspend fun downloadHole(courseId: Long, holeRef: Int): HoleImagery? {
        if (!appSettings.settings.first().aerialImagery) return null
        // The wide replay image is a different picture from the hole's own, so it has its own place in the cache.
        val key = "replay/$courseId/$holeRef"
        synchronized(cache) { cache[key]?.let { return it } }
        val built = courseImagery.downloadHole(courseId, holeRef) ?: return null
        synchronized(cache) { cache[key] = built }
        return built
    }

    override suspend fun discardDownloads(courseId: Long) {
        synchronized(cache) { cache.keys.removeAll { it.startsWith("replay/$courseId/") } }
        courseImagery.discardDownloads(courseId)
    }

    /** The course-wide image is big, and one course is in play at a time, so only one stays decoded. */
    private var overviewFor: Long? = null
    private var overviewImage: HoleImagery? = null

    override suspend fun overview(courseId: Long): HoleImagery? {
        if (!appSettings.settings.first().aerialImagery) return null
        synchronized(this) { if (overviewFor == courseId) overviewImage?.let { return it } }
        val built = courseImagery.image(courseId, OVERVIEW_IMAGERY_REF) ?: return null
        synchronized(this) {
            overviewFor = courseId
            overviewImage = built
        }
        return built
    }

    private companion object {
        const val CACHE_SIZE = 3
    }
}
