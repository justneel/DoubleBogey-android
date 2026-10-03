package com.justneel.golfrangefinder.wear.data.swing

import com.justneel.golfrangefinder.shared.swing.SwingEvent
import kotlinx.coroutines.flow.Flow

/** Emits an event each time the watch detects a golf swing. */
interface SwingSource {
    fun swings(): Flow<SwingEvent>
}
