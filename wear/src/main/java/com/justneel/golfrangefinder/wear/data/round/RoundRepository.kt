package com.justneel.golfrangefinder.wear.data.round

import com.justneel.golfrangefinder.shared.round.Round

/** Saved rounds. */
interface RoundRepository {
    suspend fun save(round: Round)
    suspend fun get(id: String): Round?

    /** All saved rounds, newest first. */
    suspend fun all(): List<Round>
}
