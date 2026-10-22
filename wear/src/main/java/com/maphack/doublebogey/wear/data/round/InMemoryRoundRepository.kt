package com.maphack.doublebogey.wear.data.round

import com.maphack.doublebogey.shared.round.Round
import javax.inject.Inject
import javax.inject.Singleton

/** The round the watch just finished, for its summary, kept in memory only. Saving a round replaces the one before it. */
@Singleton
class InMemoryRoundRepository @Inject constructor() : RoundRepository {
    @Volatile
    private var last: Round? = null

    override suspend fun save(round: Round) {
        last = round
    }

    override suspend fun get(id: String): Round? = last?.takeIf { it.id == id }

    /** There is only ever the last round, so there is nothing to trim. */
    override suspend fun trim() = Unit
}
