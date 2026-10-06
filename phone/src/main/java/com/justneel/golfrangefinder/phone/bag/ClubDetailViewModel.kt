package com.justneel.golfrangefinder.phone.bag

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.ClubDetailRoute
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.shared.club.Club
import com.justneel.golfrangefinder.shared.round.ClubReport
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
    /** With rating off, every shot counts as a good hit, so the good and bad figures say nothing. */
    val rateHits: Boolean = true,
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

    val uiState: StateFlow<ClubDetailViewState> = combine(clubBagRepository.bag, appSettings.settings, rounds) { bag, settings, rounds ->
        val club = bag.find(clubId)
        ClubDetailViewState(
            club = club,
            report = rounds?.let { ClubReport.of(clubId, it) },
            rateHits = settings.rateHits,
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

    /** Takes the club out of the bag. Shots already tracked with it keep their club. */
    fun delete() {
        viewModelScope.launch { editor.change { clubs -> clubs.filter { it.id != clubId } } }
    }

    private companion object {
        const val MIN_CARRY = 5
        const val MAX_CARRY = 350
    }
}
