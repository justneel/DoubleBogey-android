package com.maphack.doublebogey.wear.data.club

import com.maphack.doublebogey.shared.round.ClubDistances
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** How far each club goes, as the phone last sent it, kept in memory only. Empty until the phone has sent it. */
@Singleton
class InMemoryClubDistancesRepository @Inject constructor() : ClubDistancesRepository {
    private val state = MutableStateFlow(ClubDistances())
    override val distances: Flow<ClubDistances> = state.asStateFlow()

    override suspend fun save(distances: ClubDistances) {
        state.value = distances
    }
}
