package com.maphack.doublebogey.phone.data.health

import com.maphack.doublebogey.shared.exercise.ExerciseSummary

/** Where a finished round's exercise goes. The Google Health app, Fitbit, and other apps read it from Health Connect. */
interface ExerciseWriter {
    /** True when Health Connect is installed and up to date on this phone. */
    fun isAvailable(): Boolean

    /** True when the player has allowed every record type this app writes. */
    suspend fun hasPermissions(): Boolean

    /** Writes [summary] as a golf exercise. Writing the same round again replaces it, so it never appears twice. Throws if it can't write. */
    suspend fun write(summary: ExerciseSummary)
}
