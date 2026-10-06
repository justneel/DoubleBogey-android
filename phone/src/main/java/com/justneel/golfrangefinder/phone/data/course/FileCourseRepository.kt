package com.justneel.golfrangefinder.phone.data.course

import android.content.Context
import com.justneel.golfrangefinder.phone.data.server.ApiProvider
import com.justneel.golfrangefinder.phone.di.IODispatcher
import com.justneel.golfrangefinder.shared.api.CourseSummaryDto
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.CourseJson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves each downloaded course as a JSON file in the app's private storage.
 * No course comes with the app: every course is downloaded from the server.
 */
@Singleton
class FileCourseRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiProvider: ApiProvider,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : CourseRepository {

    private val directory: File get() = File(context.filesDir, "courses").also { it.mkdirs() }

    override suspend fun savedCourses(): List<Course> = withContext(ioDispatcher) {
        directory.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { runCatching { CourseJson.decode(it.readText()) }.getOrNull() }
            .sortedBy { it.name }
    }

    override suspend fun get(osmId: Long): Course? = withContext(ioDispatcher) {
        File(directory, "$osmId.json").takeIf { it.exists() }?.let { CourseJson.decode(it.readText()) }
    }

    override suspend fun download(osmId: Long): Course {
        val api = apiProvider.client()
        val course = api.course(osmId)
        withContext(ioDispatcher) { File(directory, "$osmId.json").writeText(CourseJson.encode(course)) }
        return course
    }

    override suspend fun delete(osmId: Long) {
        withContext(ioDispatcher) { File(directory, "$osmId.json").delete() }
    }

    override suspend fun findNearby(position: LatLng, radiusKm: Double): List<CourseSummaryDto> =
        apiProvider.client().nearby(position.lat, position.lon, radiusKm)

    override suspend fun search(text: String): List<CourseSummaryDto> = apiProvider.client().search(text)
}
