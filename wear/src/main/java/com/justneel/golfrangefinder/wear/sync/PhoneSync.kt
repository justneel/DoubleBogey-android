package com.justneel.golfrangefinder.wear.sync

import com.justneel.golfrangefinder.shared.round.RoundSnapshot

/** Sends this watch's copy of the round in progress to the paired phone. */
interface PhoneSync {
    /** Sends the watch's copy. The Data Layer holds it until the phone is reachable. */
    suspend fun sendRoundCopy(copy: RoundSnapshot)
}
