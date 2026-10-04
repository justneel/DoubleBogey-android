package com.justneel.golfrangefinder.phone.data.course

import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.phone.di.IODispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The aerial image of a hole, ready to draw. */
interface HoleImageryLoader {
    /** The image saved for one hole, or null if the phone has none. */
    suspend fun forHole(courseId: Long, holeRef: Int): HoleImagery?

    /** The image of the whole course, or null if the phone doesn't have it and can't get it. */
    suspend fun overview(courseId: Long): HoleImagery?
}

/**
 * Decodes the saved hole images. A hole image is a few million pixels, so only the most recent few stay decoded:
 * the hole being viewed and its neighbors.
 */
@Singleton
class DecodingHoleImageryLoader @Inject constructor(
    private val courseRepository: CourseRepository,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : HoleImageryLoader {

    private val cache = object : LinkedHashMap<String, HoleImagery?>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HoleImagery?>) = size > CACHE_SIZE
    }

    override suspend fun forHole(courseId: Long, holeRef: Int): HoleImagery? = withContext(ioDispatcher) {
        val key = "$courseId/$holeRef"
        synchronized(cache) { if (cache.containsKey(key)) return@withContext cache[key] }
        val decoded = courseRepository.imagery(courseId, holeRef)?.let { runCatching { HoleImagery.decode(it.jpeg, it.boundsJson) }.getOrNull() }
        synchronized(cache) { cache[key] = decoded }
        decoded
    }

    /** The course-wide image is big, and one course is in play at a time, so only one stays decoded. */
    private var overviewFor: Long? = null
    private var overviewImage: HoleImagery? = null

    override suspend fun overview(courseId: Long): HoleImagery? = withContext(ioDispatcher) {
        synchronized(this@DecodingHoleImageryLoader) { if (overviewFor == courseId && overviewImage != null) return@withContext overviewImage }
        val decoded = courseRepository.overview(courseId)?.let { runCatching { HoleImagery.decode(it.jpeg, it.boundsJson) }.getOrNull() }
        synchronized(this@DecodingHoleImageryLoader) {
            overviewFor = courseId
            overviewImage = decoded
        }
        decoded
    }

    private companion object {
        const val CACHE_SIZE = 3
    }
}
