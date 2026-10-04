package com.justneel.golfrangefinder.phone.data.round

import com.justneel.golfrangefinder.shared.round.RoundSnapshot

/** Keeps the round in progress, so it survives the app being closed. */
interface InProgressRoundStore {
    suspend fun save(snapshot: RoundSnapshot)
    suspend fun load(): RoundSnapshot?
    suspend fun clear()
}
