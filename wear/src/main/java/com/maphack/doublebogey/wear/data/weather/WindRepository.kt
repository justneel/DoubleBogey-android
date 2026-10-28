package com.maphack.doublebogey.wear.data.weather

import com.maphack.doublebogey.shared.weather.Wind
import kotlinx.coroutines.flow.Flow

/** The wind over the course, as the phone last sent it. Null until the phone sends it, and again when the phone turns it off or the round ends. */
interface WindRepository {
    val wind: Flow<Wind?>
    suspend fun save(wind: Wind?)
}
