package com.justneel.golfrangefinder.wear.data.imagery

import com.justneel.golfrangefinder.holemap.CourseImagery

/** Aerial imagery for the hole maps. A course without imagery still works. The map falls back to drawn shapes. */
interface ImageryRepository {
    suspend fun forCourse(courseId: Long): CourseImagery?

    /** Keeps imagery the phone sent. It replaces any imagery the watch had for the course, including the bundled image. */
    suspend fun save(courseId: Long, jpeg: ByteArray, boundsJson: String)
}
