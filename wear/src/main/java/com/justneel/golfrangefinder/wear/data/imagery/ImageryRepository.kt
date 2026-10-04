package com.justneel.golfrangefinder.wear.data.imagery

import com.justneel.golfrangefinder.holemap.HoleImagery
import kotlinx.coroutines.flow.SharedFlow

/** Aerial imagery for the hole maps, one image per hole. A hole without an image still works. The map falls back to drawn shapes. */
interface ImageryRepository {
    /** The image of one hole, or null if the watch doesn't have it. */
    suspend fun forHole(courseId: Long, holeRef: Int): HoleImagery?

    /** True if the watch has the image of one hole, without reading it. */
    suspend fun has(courseId: Long, holeRef: Int): Boolean

    /**
     * Keeps an image the phone sent. It replaces any image the watch had for the hole, including a bundled one.
     * The images arrive after the round starts, so [saved] says when each one is ready.
     */
    suspend fun save(courseId: Long, holeRef: Int, jpeg: ByteArray, boundsJson: String)

    /** Forgets every image the phone sent for a course. Images that ship inside the app stay. */
    suspend fun deleteCourse(courseId: Long)

    /** The course and hole of each image as it's saved. */
    val saved: SharedFlow<Pair<Long, Int>>
}
