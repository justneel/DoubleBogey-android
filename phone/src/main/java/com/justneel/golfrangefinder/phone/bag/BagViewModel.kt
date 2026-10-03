package com.justneel.golfrangefinder.phone.bag

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.sync.WatchSync
import com.justneel.golfrangefinder.shared.club.Club
import com.justneel.golfrangefinder.shared.club.ClubBag
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A club that can be in or out of the bag. */
data class BagItem(val club: Club, val inBag: Boolean)

data class BagViewState(
    val items: List<BagItem> = emptyList(),
) {
    val clubCount: Int get() = items.count { it.inBag }
}

@HiltViewModel
class BagViewModel @Inject constructor(
    private val clubBagRepository: ClubBagRepository,
    private val watchSync: WatchSync,
) : ViewModel() {

    val uiState: StateFlow<BagViewState> = clubBagRepository.bag
        .map { bag -> BagViewState(items = buildItems(bag)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BagViewState())

    fun setInBag(clubId: String, inBag: Boolean) = change(clubId) { it.copy(inBag = inBag) }

    /** Changes how far the player typically hits a club, in steps of [delta] yards. */
    fun adjustCarry(clubId: String, delta: Int) = change(clubId) {
        it.copy(club = it.club.copy(typicalCarryYards = (it.club.typicalCarryYards + delta).coerceIn(MIN_CARRY, MAX_CARRY)))
    }

    private fun change(clubId: String, transform: (BagItem) -> BagItem) {
        val items = uiState.value.items.map { if (it.club.id == clubId) transform(it) else it }
        viewModelScope.launch {
            val bag = ClubBag(items.filter { it.inBag }.map { it.club })
            clubBagRepository.save(bag)
            // The watch offers these clubs after each shot. Sending is best effort: it fails when no watch is paired.
            runCatching { watchSync.sendBag(bag) }
        }
    }

    /** Lists every standard club, marking the ones in the player's bag. Clubs in the bag use the player's own settings. */
    private fun buildItems(bag: ClubBag): List<BagItem> {
        val standard = ClubBag.Default.clubs.map { standardClub ->
            val own = bag.find(standardClub.id)
            BagItem(club = own ?: standardClub, inBag = own != null)
        }
        val custom = bag.clubs.filter { own -> ClubBag.Default.find(own.id) == null }.map { BagItem(it, inBag = true) }
        return standard + custom
    }

    private companion object {
        const val MIN_CARRY = 20
        const val MAX_CARRY = 350
    }
}
