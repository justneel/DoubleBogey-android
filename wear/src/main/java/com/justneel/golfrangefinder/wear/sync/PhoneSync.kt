package com.justneel.golfrangefinder.wear.sync

import com.justneel.golfrangefinder.shared.round.Round

/** Sends results to the paired phone. */
interface PhoneSync {
    /** Sends a finished round. The Data Layer holds it until the phone is reachable. */
    suspend fun sendRound(round: Round)
}
