package com.maphack.doublebogey.wear.data.swing

import kotlinx.coroutines.flow.Flow

/** Emits an event each time the watch detects a golf swing. */
interface SwingSource {
    fun swings(): Flow<SwingEvent>
}
