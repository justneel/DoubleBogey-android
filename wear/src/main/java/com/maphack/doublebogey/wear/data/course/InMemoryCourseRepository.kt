package com.maphack.doublebogey.wear.data.course

import com.maphack.doublebogey.shared.model.Course
import javax.inject.Inject
import javax.inject.Singleton

/** The courses the phone sent, kept in memory only, newest first. The watch keeps a course just while its round is on. */
@Singleton
class InMemoryCourseRepository @Inject constructor() : CourseRepository {
    private val courses = LinkedHashMap<Long, Course>()

    override suspend fun courses(): List<CourseSummary> =
        synchronized(courses) { courses.values.reversed().map { CourseSummary(it.osmId, it.name ?: "Unnamed course", it.holes.size) } }

    override suspend fun course(osmId: Long): Course? = synchronized(courses) { courses[osmId] }

    override suspend fun save(course: Course) {
        // A course that is saved again moves to the front.
        synchronized(courses) {
            courses.remove(course.osmId)
            courses[course.osmId] = course
        }
    }

    override suspend fun delete(osmId: Long) {
        synchronized(courses) { courses.remove(osmId) }
    }
}
