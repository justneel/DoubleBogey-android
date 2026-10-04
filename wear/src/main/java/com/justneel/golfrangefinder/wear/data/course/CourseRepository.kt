package com.justneel.golfrangefinder.wear.data.course

import com.justneel.golfrangefinder.shared.model.Course

data class CourseSummary(val osmId: Long, val name: String, val holeCount: Int)

/** Where the watch gets course data: courses the phone sent, plus the ones that ship inside the app. */
interface CourseRepository {
    suspend fun courses(): List<CourseSummary>
    suspend fun course(osmId: Long): Course?

    /** Keeps a course the phone sent, so it's available for play. */
    suspend fun save(course: Course)

    /** Forgets a course the phone sent. A course that ships inside the app stays. */
    suspend fun delete(osmId: Long)
}
