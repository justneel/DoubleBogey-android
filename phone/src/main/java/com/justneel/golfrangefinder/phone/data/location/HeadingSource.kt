package com.justneel.golfrangefinder.phone.data.location

import kotlinx.coroutines.flow.Flow

/** The direction the phone faces, in degrees clockwise from north. [magnetic] is true when it still needs the local declination to be true north. */
data class CompassHeading(val degrees: Float, val magnetic: Boolean)

/** Which way the player faces, for the map that guides them to the next tee. */
interface HeadingSource {
    /** A heading each time it changes. Ends at once if the phone has no compass. */
    fun headings(): Flow<CompassHeading>
}
