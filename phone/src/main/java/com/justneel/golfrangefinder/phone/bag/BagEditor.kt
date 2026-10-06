package com.justneel.golfrangefinder.phone.bag

import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.sync.WatchSync
import com.justneel.golfrangefinder.shared.club.Club
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.club.ClubCatalog
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Changes the club bag: saves it, keeps it in bag order, and sends it to the watch, which offers these clubs after each shot. */
class BagEditor @Inject constructor(
    private val clubBagRepository: ClubBagRepository,
    private val watchSync: WatchSync,
) {
    suspend fun change(transform: (List<Club>) -> List<Club>) {
        val bag = ClubBag(ClubCatalog.inBagOrder(transform(clubBagRepository.bag.first().clubs)))
        clubBagRepository.save(bag)
        // Sending is best effort: it fails when no watch is paired.
        runCatching { watchSync.sendBag(bag) }
    }
}
