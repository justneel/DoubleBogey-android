package com.justneel.golfrangefinder.wear.data.heading

import kotlinx.coroutines.flow.Flow

/** The direction the watch faces, in degrees clockwise from magnetic north. */
interface HeadingSource {
    fun headingDegrees(): Flow<Float>
}
