package com.justneel.golfrangefinder.wear.data.course

import android.content.Context
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.CourseJson
import com.justneel.golfrangefinder.wear.di.IODispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Courses on the watch: the ones the phone sent, as files in the app's storage.
 */
@Singleton
class LocalCourseRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : CourseRepository {

    private val lock = Mutex()
    private val directory: File get() = File(context.filesDir, "courses").also { it.mkdirs() }

    override suspend fun courses(): List<CourseSummary> =
        load().map { CourseSummary(it.osmId, it.name ?: "Unnamed course", it.holes.size) }

    override suspend fun course(osmId: Long): Course? = load().firstOrNull { it.osmId == osmId }

    override suspend fun save(course: Course) {
        withContext(ioDispatcher) {
            lock.withLock { File(directory, "${course.osmId}.json").writeText(CourseJson.encode(course)) }
        }
    }

    override suspend fun delete(osmId: Long) {
        withContext(ioDispatcher) {
            lock.withLock { File(directory, "$osmId.json").delete() }
        }
    }

    /** Courses from the phone, newest first. */
    private suspend fun load(): List<Course> = withContext(ioDispatcher) {
        lock.withLock {
            directory.listFiles { f -> f.extension == "json" }.orEmpty()
                .sortedByDescending { it.lastModified() }
                .mapNotNull { file -> runCatching { CourseJson.decode(file.readText()) }.getOrNull() }
                .distinctBy { it.osmId }
        }
    }
}
