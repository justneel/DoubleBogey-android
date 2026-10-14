package com.justneel.golfrangefinder.phone.rounds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.Async
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.phone.Uninitialized
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.round.ClubStats
import com.justneel.golfrangefinder.shared.round.Round
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One club's distances, with good and bad hits kept apart. */
data class ClubStatsRow(
    val clubName: String,
    val goodCount: Int,
    val goodAverageYards: Int?,
    val badCount: Int,
    val badAverageYards: Int?,
)

data class RoundsData(
    val rounds: List<Round>,
    val clubStats: List<ClubStatsRow>,
)

data class RoundsViewState(
    val data: Async<RoundsData> = Uninitialized,
)

@HiltViewModel
class RoundsViewModel @Inject constructor(
    private val roundRepository: RoundRepository,
    private val clubBagRepository: ClubBagRepository,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(RoundsViewState())
    val uiState: StateFlow<RoundsViewState> = uiStateFlow.asStateFlow()

    init {
        load()
    }

    fun load() {
        uiStateFlow.update { it.copy(data = Loading(it.data())) }
        viewModelScope.launch {
            val result = runCatching {
                val rounds = roundRepository.all()
                val bag = clubBagRepository.bag.first()
                RoundsData(rounds, statsRows(rounds, bag))
            }
            uiStateFlow.update { it.copy(data = result.fold({ d -> Success(d) }, { e -> Fail(e, it.data()) })) }
        }
    }

    /**
     * Stats for each club in bag order, and under a club with swings, a row for each of its swings, so the distance of a half
     * swing isn't mixed into the club's full swing. Clubs and swings with no measured shots are left out.
     */
    private fun statsRows(rounds: List<Round>, bag: ClubBag): List<ClubStatsRow> {
        val stats = ClubStats.compute(rounds.flatMap { it.allShots })
        return bag.clubs.flatMap { club ->
            val full = stats[ClubStats.key(club.id)]?.let { ClubStatsRow(club.name, it.goodCount, it.goodAverageYards, it.badCount, it.badAverageYards) }
            val swings = club.swings.mapNotNull { swing ->
                stats[ClubStats.key(club.id, swing.id)]?.let { ClubStatsRow("${club.name} · ${swing.name}", it.goodCount, it.goodAverageYards, it.badCount, it.badAverageYards) }
            }
            listOfNotNull(full) + swings
        }
    }
}
