package com.justneel.golfrangefinder.wear.data.imagery

import androidx.compose.ui.graphics.ImageBitmap
import com.justneel.golfrangefinder.shared.imagery.ImageBounds

/** An aerial image of a course and where it sits on the map. */
class CourseImagery(val image: ImageBitmap, val bounds: ImageBounds)

/** Aerial imagery for the hole maps. A course without imagery still works. The map falls back to drawn shapes. */
interface ImageryRepository {
    suspend fun forCourse(courseId: Long): CourseImagery?

    /** Keeps imagery the phone sent. It replaces any imagery the watch had for the course, including the bundled image. */
    suspend fun save(courseId: Long, jpeg: ByteArray, boundsJson: String)
}
