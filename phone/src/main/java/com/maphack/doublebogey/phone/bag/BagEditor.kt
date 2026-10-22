package com.maphack.doublebogey.phone.bag

import com.maphack.doublebogey.phone.data.bag.ClubBagRepository
import com.maphack.doublebogey.phone.sync.WatchSync
import com.maphack.doublebogey.phone.debug.DebugLog
import com.maphack.doublebogey.shared.club.Club
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.club.ClubCatalog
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
        val sent = runCatching { watchSync.sendBag(bag) }
        DebugLog.log("Bag") {
            "saved ${bag.clubs.size} clubs, ${bag.clubs.sumOf { it.swings.size }} swings; sent to the watch: " +
                sent.fold({ "ok" }, { "failed: ${it.message}" })
        }
    }
}
