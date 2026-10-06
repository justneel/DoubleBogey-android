package com.justneel.golfrangefinder.phone.bag

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.shared.club.Club
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.club.ClubCatalog
import com.justneel.golfrangefinder.shared.club.ClubCategory
import com.justneel.golfrangefinder.shared.round.ClubReport
import com.justneel.golfrangefinder.shared.round.Round
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A club in the bag. [averageYards] is what the player's saved rounds say, or null before any shot with it was measured. */
data class BagClub(val club: Club, val averageYards: Int?)

/** One group of clubs to add from, and how many of its clubs aren't in the bag yet. */
data class CategoryOption(val category: ClubCategory, val available: Int)

/** The sheet that adds a club. It lists the groups first, then the clubs of the group the player chose. */
data class ClubPicker(
    /** The group chosen, or null while the groups are showing. */
    val category: ClubCategory? = null,
    val categories: List<CategoryOption> = emptyList(),
    /** The clubs of [category] that aren't in the bag. */
    val clubs: List<Club> = emptyList(),
)

data class BagViewState(
    val clubs: List<BagClub> = emptyList(),
    /** Null while the sheet that adds a club is closed. */
    val picker: ClubPicker? = null,
) {
    val clubCount: Int get() = clubs.size
}

@HiltViewModel
class BagViewModel @Inject constructor(
    private val editor: BagEditor,
    clubBagRepository: ClubBagRepository,
    private val roundRepository: RoundRepository,
) : ViewModel() {

    private val rounds = MutableStateFlow<List<Round>>(emptyList())

    /** Whether the sheet is open, and which group it shows. */
    private val picker = MutableStateFlow<PickerStep?>(null)

    private data class PickerStep(val category: ClubCategory?)

    val uiState: StateFlow<BagViewState> = combine(clubBagRepository.bag, rounds, picker) { bag, rounds, step ->
        BagViewState(
            clubs = bag.clubs.map { BagClub(it, ClubReport.of(it.id, rounds).averageYards) },
            picker = step?.let { pickerFor(it, bag) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BagViewState())

    init {
        viewModelScope.launch { rounds.value = runCatching { roundRepository.all() }.getOrDefault(emptyList()) }
    }

    private fun pickerFor(step: PickerStep, bag: ClubBag): ClubPicker {
        fun missing(category: ClubCategory) = ClubCatalog.clubs(category).filter { bag.find(it.id) == null }
        return ClubPicker(
            category = step.category,
            categories = ClubCategory.entries.map { CategoryOption(it, missing(it).size) },
            clubs = step.category?.let(::missing).orEmpty(),
        )
    }

    fun onAddClicked() = picker.update { PickerStep(category = null) }

    /** Opens a group's clubs. The putter is the only club in its group, so choosing it adds it. */
    fun onCategoryChosen(category: ClubCategory) {
        if (category == ClubCategory.Putter) {
            ClubCatalog.clubs(category).firstOrNull()?.let { onClubChosen(it.id) }
        } else {
            picker.update { PickerStep(category) }
        }
    }

    /** Adds the club to the bag and closes the sheet. */
    fun onClubChosen(clubId: String) {
        val club = ClubCatalog.find(clubId) ?: return
        picker.value = null
        viewModelScope.launch { editor.change { clubs -> if (clubs.any { it.id == clubId }) clubs else clubs + club } }
    }

    /** Back in the sheet goes from a group's clubs to the groups, then closes it. */
    fun onPickerBack() = picker.update { if (it?.category != null) PickerStep(null) else null }

    fun onPickerDismissed() {
        picker.value = null
    }
}
