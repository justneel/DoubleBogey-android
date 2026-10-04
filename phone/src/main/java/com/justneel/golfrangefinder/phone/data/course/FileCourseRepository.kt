package com.justneel.golfrangefinder.phone.data.course

import android.content.Context
import com.justneel.golfrangefinder.phone.data.server.ApiProvider
import com.justneel.golfrangefinder.phone.di.IODispatcher
import com.justneel.golfrangefinder.shared.api.CourseSummaryDto
import com.justneel.golfrangefinder.shared.api.MosaicImage
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.imagery.ImageBounds
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.CourseJson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves each downloaded course as a JSON file, with an image of each hole next to it, in the app's private storage.
 * The first time it runs, it copies the courses bundled in `assets/courses`, so there's a course to try before
 * the server is set up.
 */
@Singleton
class FileCourseRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiProvider: ApiProvider,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : CourseRepository {

    private val seedLock = Mutex()
    private var seeded = false

    private val directory: File get() = File(context.filesDir, "courses").also { it.mkdirs() }
    private val imageryDirectory: File get() = File(context.filesDir, "imagery").also { it.mkdirs() }

    override suspend fun savedCourses(): List<Course> = withContext(ioDispatcher) {
        seedIfNeeded()
        directory.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { runCatching { CourseJson.decode(it.readText()) }.getOrNull() }
            .sortedBy { it.name }
    }

    override suspend fun get(osmId: Long): Course? = withContext(ioDispatcher) {
        seedIfNeeded()
        File(directory, "$osmId.json").takeIf { it.exists() }?.let { CourseJson.decode(it.readText()) }
    }

    override suspend fun imagery(osmId: Long, holeRef: Int): StoredImagery? = withContext(ioDispatcher) {
        val image = File(imageryDirectory, "$osmId/$holeRef.jpg")
        val bounds = File(imageryDirectory, "$osmId/$holeRef.json")
        if (!image.exists() || !bounds.exists()) return@withContext null
        val boundsJson = bounds.readText()
        StoredImagery(image.readBytes(), ImageBounds.decode(boundsJson), boundsJson)
    }

    override suspend fun download(osmId: Long): Course {
        val api = apiProvider.client()
        val course = api.course(osmId)
        withContext(ioDispatcher) { File(directory, "$osmId.json").writeText(CourseJson.encode(course)) }
        // The course is usable without imagery, so a hole whose image fails doesn't fail the download.
        val gate = Semaphore(PARALLEL_IMAGE_DOWNLOADS)
        coroutineScope {
            course.holes.map { hole ->
                async {
                    gate.withPermit {
                        runCatching { api.holeImagery(osmId, hole.ref) }.onSuccess { image -> saveImagery(osmId, hole.ref, image) }
                    }
                }
            }.awaitAll()
        }
        return course
    }

    override suspend fun delete(osmId: Long) {
        withContext(ioDispatcher) {
            File(directory, "$osmId.json").delete()
            File(imageryDirectory, "$osmId").deleteRecursively()
        }
    }

    private suspend fun saveImagery(osmId: Long, holeRef: Int, image: MosaicImage) = withContext(ioDispatcher) {
        val folder = File(imageryDirectory, "$osmId").also { it.mkdirs() }
        File(folder, "$holeRef.jpg").writeBytes(image.jpeg)
        File(folder, "$holeRef.json").writeText(Json.encodeToString(ImageBounds.serializer(), image.info.bounds))
    }

    override suspend fun findNearby(position: LatLng, radiusKm: Double): List<CourseSummaryDto> =
        apiProvider.client().nearby(position.lat, position.lon, radiusKm)

    override suspend fun search(text: String): List<CourseSummaryDto> = apiProvider.client().search(text)

    private suspend fun seedIfNeeded() = seedLock.withLock {
        if (seeded) return
        if (directory.listFiles { f -> f.extension == "json" }.isNullOrEmpty()) {
            for (name in context.assets.list(ASSET_DIR).orEmpty().filter { it.endsWith(".json") }) {
                val text = context.assets.open("$ASSET_DIR/$name").bufferedReader().use { it.readText() }
                val course = CourseJson.decode(text)
                File(directory, "${course.osmId}.json").writeText(text)
            }
        }
        seeded = true
    }

    private companion object {
        const val ASSET_DIR = "courses"

        /** The hole images are large, so a few at a time keeps the phone and the server from straining. */
        const val PARALLEL_IMAGE_DOWNLOADS = 3
    }
}
