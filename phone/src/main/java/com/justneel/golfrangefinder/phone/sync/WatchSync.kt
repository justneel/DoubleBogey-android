package com.justneel.golfrangefinder.phone.sync

import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.round.RoundSnapshot

/** Sends data to the paired watch. */
interface WatchSync {
    /** Sends a course for the watch to play. Throws if the Data Layer isn't available (for example, no watch is paired). */
    suspend fun sendCourse(course: Course)

    /** Sends the aerial image of one hole and the JSON that says where it sits on the map. */
    suspend fun sendImagery(courseId: Long, holeRef: Int, jpeg: ByteArray, boundsJson: String)

    /** Sends the club bag. */
    suspend fun sendBag(bag: ClubBag)

    /** Sends the phone's copy of the round in progress. The Data Layer holds it until the watch is reachable. */
    suspend fun sendRoundCopy(copy: RoundSnapshot)

    /** Deletes every copy of a round from the Data Layer, from the phone and the watch. */
    suspend fun deleteRoundCopies()
}
