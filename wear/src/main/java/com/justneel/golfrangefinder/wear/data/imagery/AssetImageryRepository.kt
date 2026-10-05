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
 * Reads the image and bounds of a hole from `<courseId>/<hole>.jpg` and `<courseId>/<hole>.json`. It looks in the
 * app's storage first (where images from the phone go), then in `assets/imagery`, which ships with the app.
 */
@Singleton
class AssetImageryRepository @Inject constructor(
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
        storedFiles(courseId, holeRef).let { (image, bounds) -> image.exists() && bounds.exists() } ||
            "$holeRef.jpg" in context.assets.list("$ASSET_DIR/$courseId").orEmpty()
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
        val boundsJson: String
        val bytes: ByteArray
        if (image.exists() && bounds.exists()) {
            boundsJson = bounds.readText()
            bytes = image.readBytes()
        } else {
            val folder = "$ASSET_DIR/$courseId"
            val names = context.assets.list(folder).orEmpty()
            if ("$holeRef.jpg" !in names || "$holeRef.json" !in names) return null
            boundsJson = context.assets.open("$folder/$holeRef.json").bufferedReader().use { it.readText() }
            bytes = context.assets.open("$folder/$holeRef.jpg").use { it.readBytes() }
        }
        return HoleImagery.decode(bytes, boundsJson)
    }

    private companion object {
        const val ASSET_DIR = "imagery"
        const val CACHE_SIZE = 4
    }
}
