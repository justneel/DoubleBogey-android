package com.justneel.golfrangefinder.phone.data.round

import com.justneel.golfrangefinder.shared.round.Round

/** Rounds played. The watch sends them here when they finish. */
interface RoundRepository {
    suspend fun save(round: Round)

    suspend fun get(id: String): Round?

    /** Removes the round from the history. Does nothing if it isn't saved. */
    suspend fun delete(id: String)

    /** All saved rounds, newest first. */
    suspend fun all(): List<Round>
}
