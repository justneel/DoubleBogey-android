package com.justneel.golfrangefinder.wear

/** Route names and argument keys for the watch app's screens. */
object Routes {
    /** The first screen. It waits for the phone to start a round. */
    const val WAITING = "waiting"

    const val ARG_COURSE_ID = "courseId"
    const val ARG_STARTING_HOLE = "startingHole"
    const val ROUND = "round/{$ARG_COURSE_ID}/{$ARG_STARTING_HOLE}"

    const val ARG_ROUND_ID = "roundId"
    const val SUMMARY = "summary/{$ARG_ROUND_ID}"

    /** Pass as the starting hole to continue the round saved on the watch. */
    const val RESUME_ROUND = 0

    fun round(courseId: Long, startingHole: Int) = "round/$courseId/$startingHole"
    fun summary(roundId: String) = "summary/$roundId"
}
