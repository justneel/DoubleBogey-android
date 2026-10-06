package com.justneel.golfrangefinder.phone.data.course

import com.justneel.golfrangefinder.shared.api.CourseSummaryDto
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.model.Course

/** Courses on the phone: the ones downloaded from the server for offline use, plus searching the server for more. */
interface CourseRepository {
    /** Courses saved on the phone, sorted by name. */
    suspend fun savedCourses(): List<Course>

    suspend fun get(osmId: Long): Course?

    /** Downloads a course and its scorecard from the server and saves them. The aerial imagery isn't part of it: see [com.justneel.golfrangefinder.phone.data.imagery.CourseImagery]. */
    suspend fun download(osmId: Long): Course

    suspend fun delete(osmId: Long)

    /** Courses on the server near [position], nearest first. */
    suspend fun findNearby(position: LatLng, radiusKm: Double = 15.0): List<CourseSummaryDto>

    /** Courses on the server whose name contains [text]. */
    suspend fun search(text: String): List<CourseSummaryDto>
}
