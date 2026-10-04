package com.justneel.golfrangefinder.phone.sync

import kotlinx.coroutines.flow.Flow

/** Whether the paired watch is connected right now. */
interface WatchConnection {
    /** True while a watch is connected. Emits again when that changes. */
    fun connected(): Flow<Boolean>
}
