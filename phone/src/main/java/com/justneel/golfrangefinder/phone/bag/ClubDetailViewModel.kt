package com.justneel.golfrangefinder.phone.bag

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.ClubDetailRoute
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.shared.club.Club
import com.justneel.golfrangefinder.shared.club.ClubCatalog
import com.justneel.golfrangefinder.shared.round.ClubReport
import com.justneel.golfrangefinder.shared.round.SwingFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ClubDetailViewState(
    val club: Club? = null,
    val report: ClubReport? = null,
    /** Which of the club's shots the report is about. */
    val swingFilter: SwingFilter = SwingFilter.All,
    /** With rating off, every shot counts as a good hit, so the good and bad figures say nothing. */
    val rateHits: Boolean = true,
    /** The player has tracked shots with the club (with any swing), so its typical distance isn't used and isn't shown. */
    val hasShots: Boolean = false,
    val loaded: Boolean = false,
    /** The club is gone from the bag (the player deleted it), so the screen closes. */
    val closed: Boolean = false,
)

@HiltViewModel
class ClubDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val editor: BagEditor,
    clubBagRepository: ClubBagRepository,
    appSettings: AppSettingsRepository,
    private val roundRepository: RoundRepository,
) : ViewModel() {

    private val clubId: String = checkNotNull(savedStateHandle[ClubDetailRoute::clubId.name])

    private val rounds = MutableStateFlow<List<com.justneel.golfrangefinder.shared.round.Round>?>(null)
    private val swingFilter = MutableStateFlow<SwingFilter>(SwingFilter.All)

    val uiState: StateFlow<ClubDetailViewState> = combine(clubBagRepository.bag, appSettings.settings, rounds, swingFilter) { bag, settings, rounds, filter ->
        val club = bag.find(clubId)
        // A swing that was taken out of the bag is no longer one to look at.
        val shown = if (filter is SwingFilter.Only && club?.swing(filter.swingId) == null) SwingFilter.All else filter
        ClubDetailViewState(
            club = club,
            swingFilter = shown,
            report = rounds?.let { ClubReport.of(clubId, it, shown) },
            rateHits = settings.rateHits,
            hasShots = rounds?.let { ClubReport.of(clubId, it, SwingFilter.All).shotCount > 0 } == true,
            loaded = rounds != null,
            closed = club == null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClubDetailViewState())

    init {
        viewModelScope.launch { rounds.value = runCatching { roundRepository.all() }.getOrDefault(emptyList()) }
    }

    /** Changes how far the player typically hits the club, in steps of [delta] yards. It's the estimate used until shots are tracked. */
    fun adjustCarry(delta: Int) {
        viewModelScope.launch {
            editor.change { clubs ->
                clubs.map { if (it.id == clubId) it.copy(typicalCarryYards = (it.typicalCarryYards + delta).coerceIn(MIN_CARRY, MAX_CARRY)) else it }
            }
        }
    }

    /** Puts the typical distance back to the catalog's estimate for the club. */
    fun resetCarry() {
        val default = ClubCatalog.find(clubId)?.typicalCarryYards ?: return
        viewModelScope.launch {
            editor.change { clubs -> clubs.map { if (it.id == clubId) it.copy(typicalCarryYards = default) else it } }
        }
    }

    fun onSwingFilterChanged(filter: SwingFilter) {
        swingFilter.value = filter
    }

    /** Adds a way of swinging the club that goes [carryYards]. A blank name adds nothing. */
    fun addSwing(name: String, carryYards: Int) {
        if (name.isBlank()) return
        viewModelScope.launch {
            editor.change { clubs -> clubs.map { if (it.id == clubId) it.withSwing(name, carryYards.coerceIn(MIN_CARRY, MAX_CARRY)) else it } }
        }
    }

    /** Takes a swing out of the club. Shots already tracked with it keep it. */
    fun removeSwing(swingId: String) {
        viewModelScope.launch { editor.change { clubs -> clubs.map { if (it.id == clubId) it.withoutSwing(swingId) else it } } }
    }

    /** Changes how far the player aims to hit a swing, in steps of [delta] yards. */
    fun adjustSwingCarry(swingId: String, delta: Int) {
        viewModelScope.launch {
            editor.change { clubs ->
                clubs.map { club ->
                    val current = club.swing(swingId)
                    if (club.id == clubId && current != null) club.withSwingCarry(swingId, (current.carryYards + delta).coerceIn(MIN_CARRY, MAX_CARRY)) else club
                }
            }
        }
    }

    /** Takes the club out of the bag. Shots already tracked with it keep their club. */
    fun delete() {
        viewModelScope.launch { editor.change { clubs -> clubs.filter { it.id != clubId } } }
    }

    private companion object {
        const val MIN_CARRY = 5
        const val MAX_CARRY = 350
    }
}
