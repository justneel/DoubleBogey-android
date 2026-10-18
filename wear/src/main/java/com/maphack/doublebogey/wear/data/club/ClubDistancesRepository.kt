package com.maphack.doublebogey.wear.data.club

import com.maphack.doublebogey.shared.round.ClubDistances
import kotlinx.coroutines.flow.Flow

/** How far each club goes, as the phone last sent it. Empty until the phone has sent it. */
interface ClubDistancesRepository {
    val distances: Flow<ClubDistances>
    suspend fun save(distances: ClubDistances)
}
