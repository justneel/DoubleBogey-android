package com.justneel.golfrangefinder.wear.data.imagery

import android.content.Context
import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.shared.imagery.ImageBounds
import com.justneel.golfrangefinder.wear.di.IODispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the images the phone sends, as `<courseId>/<hole>.jpg` and `<courseId>/<hole>.json` in the app's storage. The
 * watch never fetches imagery itself, and none ships with the app.
 */
@Singleton
class FileImageryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : ImageryRepository {

    /**
     * The decoded images the screens use. A hole image is a few million pixels, so only the most recent few stay in
     * memory: the hole being played and the next one.
     */
    private val cache = object : LinkedHashMap<String, HoleImagery?>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HoleImagery?>) = size > CACHE_SIZE
    }

    private val savedFlow = MutableSharedFlow<Pair<Long, Int>>(extraBufferCapacity = 16)
    override val saved: SharedFlow<Pair<Long, Int>> = savedFlow.asSharedFlow()

    override suspend fun forHole(courseId: Long, holeRef: Int): HoleImagery? = withContext(ioDispatcher) {
        val key = "$courseId/$holeRef"
        synchronized(cache) { if (cache.containsKey(key)) return@withContext cache[key] }
        val loaded = runCatching { load(courseId, holeRef) }.getOrNull()
        synchronized(cache) { cache[key] = loaded }
        loaded
    }

    override suspend fun has(courseId: Long, holeRef: Int): Boolean = withContext(ioDispatcher) {
        storedFiles(courseId, holeRef).let { (image, bounds) -> image.exists() && bounds.exists() }
    }

    override suspend fun save(courseId: Long, holeRef: Int, jpeg: ByteArray, boundsJson: String) {
        withContext(ioDispatcher) {
            // Check the bounds are readable before replacing anything.
            ImageBounds.decode(boundsJson)
            val (image, bounds) = storedFiles(courseId, holeRef)
            image.parentFile?.mkdirs()
            image.writeBytes(jpeg)
            bounds.writeText(boundsJson)
            synchronized(cache) { cache.remove("$courseId/$holeRef") }
        }
        savedFlow.emit(courseId to holeRef)
    }

    override suspend fun deleteCourse(courseId: Long) {
        withContext(ioDispatcher) {
            File(File(context.filesDir, "imagery"), "$courseId").deleteRecursively()
            synchronized(cache) { cache.keys.removeAll { it.startsWith("$courseId/") } }
        }
    }

    private fun storedFiles(courseId: Long, holeRef: Int): Pair<File, File> {
        val folder = File(File(context.filesDir, "imagery"), "$courseId")
        return File(folder, "$holeRef.jpg") to File(folder, "$holeRef.json")
    }

    private fun load(courseId: Long, holeRef: Int): HoleImagery? {
        val (image, bounds) = storedFiles(courseId, holeRef)
        if (!image.exists() || !bounds.exists()) return null
        return HoleImagery.decode(image.readBytes(), bounds.readText())
    }

    private companion object {
        const val CACHE_SIZE = 4
    }
}
