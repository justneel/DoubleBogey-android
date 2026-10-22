package com.maphack.doublebogey.wear.data.bag

import com.maphack.doublebogey.shared.club.ClubBag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The club bag the phone sent, kept in memory only. The watch stores nothing of its own: the phone sends the bag when a round
 * starts or resumes and whenever the player edits it, and a watch app that has just started takes it from the Data Layer.
 */
@Singleton
class InMemoryClubBagRepository @Inject constructor() : ClubBagRepository {
    private val state = MutableStateFlow(ClubBag.Default)
    override val bag: Flow<ClubBag> = state.asStateFlow()

    override suspend fun save(bag: ClubBag) {
        state.value = bag
    }
}
