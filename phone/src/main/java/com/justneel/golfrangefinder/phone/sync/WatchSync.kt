package com.justneel.golfrangefinder.phone.sync

import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.model.Course

/** Sends data to the paired watch. */
interface WatchSync {
    /** Sends a course for the watch to play. Throws if the Data Layer isn't available (for example, no watch is paired). */
    suspend fun sendCourse(course: Course)

    /** Sends a course's aerial image and the JSON that says where it sits on the map. */
    suspend fun sendImagery(courseId: Long, jpeg: ByteArray, boundsJson: String)

    /** Sends the club bag. */
    suspend fun sendBag(bag: ClubBag)
}
