package com.maphack.doublebogey.wear.data.imagery

import com.maphack.doublebogey.holemap.HoleImagery
import com.maphack.doublebogey.shared.imagery.ImageBounds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import com.maphack.doublebogey.wear.di.IODispatcher
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The images the phone sends, kept in memory only (the JPEG and its bounds, a few megabytes for a whole course). The watch never
 * fetches imagery itself, none ships with the app, and nothing is written to the watch's storage.
 */
@Singleton
class InMemoryImageryRepository @Inject constructor(
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : ImageryRepository {
    private class Stored(val jpeg: ByteArray, val boundsJson: String)

    private val stored = HashMap<String, Stored>()

    /**
     * The decoded images the screens use. A hole image is a few million pixels, so only the most recent few stay decoded: the hole
     * being played and the next one.
     */
    private val cache = object : LinkedHashMap<String, HoleImagery?>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HoleImagery?>) = size > CACHE_SIZE
    }
    private val savedFlow = MutableSharedFlow<Pair<Long, Int>>(extraBufferCapacity = 16)
    override val saved: SharedFlow<Pair<Long, Int>> = savedFlow.asSharedFlow()

    override suspend fun forHole(courseId: Long, holeRef: Int): HoleImagery? = withContext(ioDispatcher) {
        val key = "$courseId/$holeRef"
        synchronized(cache) { if (cache.containsKey(key)) return@withContext cache[key] }
        val image = synchronized(stored) { stored[key] }
        val decoded = image?.let { runCatching { HoleImagery.decode(it.jpeg, it.boundsJson) }.getOrNull() }
        synchronized(cache) { cache[key] = decoded }
        decoded
    }

    override suspend fun has(courseId: Long, holeRef: Int): Boolean = synchronized(stored) { "$courseId/$holeRef" in stored }

    override suspend fun save(courseId: Long, holeRef: Int, jpeg: ByteArray, boundsJson: String) {
        // Check the bounds are readable before replacing anything.
        ImageBounds.decode(boundsJson)
        val key = "$courseId/$holeRef"
        synchronized(stored) { stored[key] = Stored(jpeg, boundsJson) }
        synchronized(cache) { cache.remove(key) }
        savedFlow.emit(courseId to holeRef)
    }

    override suspend fun deleteCourse(courseId: Long) {
        synchronized(stored) { stored.keys.removeAll { it.startsWith("$courseId/") } }
        synchronized(cache) { cache.keys.removeAll { it.startsWith("$courseId/") } }
    }

    private companion object {
        const val CACHE_SIZE = 4
    }
}
