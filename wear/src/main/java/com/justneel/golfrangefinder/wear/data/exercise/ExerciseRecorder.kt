package com.justneel.golfrangefinder.wear.data.exercise

/**
 * Records the round as a golf exercise: heart rate, calories, steps, and distance from the watch's sensors. When the
 * round ends, the summary goes to the phone, which writes it to Health Connect.
 */
interface ExerciseRecorder {
    /** Starts recording [roundId]. Does nothing if that round is already being recorded. A different round being recorded is dropped. */
    suspend fun start(roundId: String)

    /** Stops recording and sends what was measured to the phone. Does nothing if nothing is being recorded. */
    suspend fun finish()

    /** Stops recording and throws away what was measured, such as when the round is replaced or the setting is turned off. */
    suspend fun abandon()
}
