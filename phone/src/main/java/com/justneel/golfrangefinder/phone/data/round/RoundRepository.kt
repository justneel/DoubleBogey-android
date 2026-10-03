package com.justneel.golfrangefinder.phone.data.round

import com.justneel.golfrangefinder.shared.round.Round

/** Rounds played. The watch sends them here when they finish. */
interface RoundRepository {
    suspend fun save(round: Round)

    suspend fun get(id: String): Round?

    /** All saved rounds, newest first. */
    suspend fun all(): List<Round>
}
