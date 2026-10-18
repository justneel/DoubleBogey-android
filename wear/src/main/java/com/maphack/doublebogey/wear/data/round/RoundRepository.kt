package com.maphack.doublebogey.wear.data.round

import com.maphack.doublebogey.shared.round.Round

/**
 * The round the watch just finished, kept for its summary. The watch holds no history: the phone does, and sends what the watch needs
 * (see `ClubDistances`). Saving a round replaces the one before it.
 */
interface RoundRepository {
    /** Saves [round] and deletes every other saved round. */
    suspend fun save(round: Round)
    suspend fun get(id: String): Round?

    /** Deletes every saved round except the newest. It clears what an older version of the app left behind. */
    suspend fun trim()
}
