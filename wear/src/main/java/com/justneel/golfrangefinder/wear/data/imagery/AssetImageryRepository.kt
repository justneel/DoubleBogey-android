package com.justneel.golfrangefinder.wear.data.imagery

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import com.justneel.golfrangefinder.shared.imagery.ImageBounds
import com.justneel.golfrangefinder.wear.di.IODispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads a course's image and bounds from `<courseId>.jpg` and `<courseId>.json`. It looks in the app's
 * storage first (where imagery from the phone will go), then in `assets/imagery`, which ships with the app.
 */
@Singleton
class AssetImageryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : ImageryRepository {

    private val cache = HashMap<Long, CourseImagery?>()

    override suspend fun forCourse(courseId: Long): CourseImagery? = withContext(ioDispatcher) {
        synchronized(cache) { if (cache.containsKey(courseId)) return@withContext cache[courseId] }
        val loaded = runCatching { load(courseId) }.getOrNull()
        synchronized(cache) { cache[courseId] = loaded }
        loaded
    }

    override suspend fun save(courseId: Long, jpeg: ByteArray, boundsJson: String) {
        withContext(ioDispatcher) {
            // Check the bounds are readable before replacing anything.
            ImageBounds.decode(boundsJson)
            val directory = File(context.filesDir, "imagery").also { it.mkdirs() }
            File(directory, "$courseId.jpg").writeBytes(jpeg)
            File(directory, "$courseId.json").writeText(boundsJson)
            synchronized(cache) { cache.remove(courseId) }
        }
    }

    private fun load(courseId: Long): CourseImagery? {
        val stored = File(context.filesDir, "imagery")
        val boundsJson: String
        val bytes: ByteArray
        if (File(stored, "$courseId.jpg").exists() && File(stored, "$courseId.json").exists()) {
            boundsJson = File(stored, "$courseId.json").readText()
            bytes = File(stored, "$courseId.jpg").readBytes()
        } else {
            val names = context.assets.list(ASSET_DIR).orEmpty()
            if ("$courseId.jpg" !in names || "$courseId.json" !in names) return null
            boundsJson = context.assets.open("$ASSET_DIR/$courseId.json").bufferedReader().use { it.readText() }
            bytes = context.assets.open("$ASSET_DIR/$courseId.jpg").use { it.readBytes() }
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return CourseImagery(bitmap.asImageBitmap(), ImageBounds.decode(boundsJson))
    }

    private companion object {
        const val ASSET_DIR = "imagery"
    }
}
