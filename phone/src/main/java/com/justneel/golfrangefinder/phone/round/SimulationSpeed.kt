package com.justneel.golfrangefinder.phone.round

/**
 * How fast the virtual player moves while a simulation arrow is held. A step happens every [STEP_INTERVAL_MS], and it
 * grows the longer the arrow is held, from [START_METERS] to [MAX_METERS] over [RAMP_MS]. A short press places the
 * player precisely, and holding crosses a hole in a few seconds.
 */
internal object SimulationSpeed {
    /** How often a held arrow steps. */
    const val STEP_INTERVAL_MS = 100L

    /** The step at the first touch, which is about 10 m/s. */
    const val START_METERS = 1.0

    /** The longest step, about 60 m/s. */
    const val MAX_METERS = 6.0

    /** How long the arrow is held before it reaches the longest step. */
    const val RAMP_MS = 3_000L

    /** How far one step goes when the arrow has been held for [heldMs]. */
    fun metersPerStep(heldMs: Long): Double {
        val progress = (heldMs.toDouble() / RAMP_MS).coerceIn(0.0, 1.0)
        return START_METERS + (MAX_METERS - START_METERS) * progress
    }
}
