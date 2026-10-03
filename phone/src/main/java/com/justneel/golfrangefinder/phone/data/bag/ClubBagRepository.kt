package com.justneel.golfrangefinder.phone.data.bag

import com.justneel.golfrangefinder.shared.club.ClubBag
import kotlinx.coroutines.flow.Flow

/** The player's club bag. Falls back to [ClubBag.Default] until the player sets one up. */
interface ClubBagRepository {
    val bag: Flow<ClubBag>
    suspend fun save(bag: ClubBag)
}
