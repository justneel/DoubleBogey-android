package com.justneel.golfrangefinder.phone.data.course

import com.justneel.golfrangefinder.shared.api.CourseSummaryDto
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.imagery.ImageBounds
import com.justneel.golfrangefinder.shared.model.Course

/** An aerial image of one hole, saved on the phone. */
class StoredImagery(val jpeg: ByteArray, val bounds: ImageBounds, val boundsJson: String)

/** Courses on the phone: the ones downloaded from the server for offline use, plus searching the server for more. */
interface CourseRepository {
    /** Courses saved on the phone, sorted by name. */
    suspend fun savedCourses(): List<Course>

    suspend fun get(osmId: Long): Course?

    /** The image saved for one hole of a course, or null if there isn't one. */
    suspend fun imagery(osmId: Long, holeRef: Int): StoredImagery?

    /**
     * The image of the whole course, which the map draws under the hole images. It's saved with the course. A course
     * downloaded before it was saved gets it the first time it's asked for, and the result is null if the server can't be
     * reached.
     */
    suspend fun overview(osmId: Long): StoredImagery?

    /** Downloads a course, its scorecard, and an image of each hole from the server and saves them. Imagery is best effort. */
    suspend fun download(osmId: Long): Course

    suspend fun delete(osmId: Long)

    /** Courses on the server near [position], nearest first. */
    suspend fun findNearby(position: LatLng, radiusKm: Double = 15.0): List<CourseSummaryDto>

    /** Courses on the server whose name contains [text]. */
    suspend fun search(text: String): List<CourseSummaryDto>
}
