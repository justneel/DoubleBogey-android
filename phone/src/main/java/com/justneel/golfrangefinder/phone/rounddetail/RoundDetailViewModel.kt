package com.justneel.golfrangefinder.phone.rounddetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.Async
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.RoundDetailRoute
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.phone.Uninitialized
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.health.ExerciseResults
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.ShotRating
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ShotRow(
    val strokeNumber: Int,
    val clubName: String,
    val distanceYards: Int?,
    val rating: ShotRating,
)

data class HoleResultRow(
    val holeRef: Int,
    val strokes: Int,
    val putts: Int,
    val shots: List<ShotRow>,
    val penalties: Int = 0,
)

data class RoundDetail(
    val roundId: String,
    val courseName: String?,
    val totalStrokes: Int,
    val holes: List<HoleResultRow>,
)

data class RoundDetailViewState(
    val detail: Async<RoundDetail> = Uninitialized,
    /** True once the round has been deleted, and there is nothing left to show. */
    val deleted: Boolean = false,
)

@HiltViewModel
class RoundDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val roundRepository: RoundRepository,
    private val clubBagRepository: ClubBagRepository,
    private val exerciseResults: ExerciseResults,
) : ViewModel() {

    // Type-safe navigation stores each route argument in the SavedStateHandle under its property name.
    private val roundId: String = checkNotNull(savedStateHandle[RoundDetailRoute::roundId.name])

    private val uiStateFlow = MutableStateFlow(RoundDetailViewState())
    val uiState: StateFlow<RoundDetailViewState> = uiStateFlow.asStateFlow()

    init {
        load()
    }

    fun load() {
        uiStateFlow.update { it.copy(detail = Loading(it.detail())) }
        viewModelScope.launch {
            val result = runCatching {
                val round = roundRepository.get(roundId) ?: error("Round not found")
                toDetail(round, clubBagRepository.bag.first())
            }
            uiStateFlow.update { it.copy(detail = result.fold({ d -> Success(d) }, { e -> Fail(e, it.detail()) })) }
        }
    }

    /** Removes the round from the history, with what the watch measured during it. */
    fun delete() {
        viewModelScope.launch {
            val result = runCatching {
                roundRepository.delete(roundId)
                exerciseResults.delete(roundId)
            }
            // A round that couldn't be deleted is still there, so the screen stays.
            if (result.isSuccess) uiStateFlow.update { it.copy(deleted = true) }
        }
    }

    /** Names clubs from the bag, then from the standard clubs (a shot may use a club since removed from the bag). */
    private fun toDetail(round: Round, bag: ClubBag) = RoundDetail(
        roundId = round.id,
        courseName = round.courseName,
        totalStrokes = round.totalStrokes,
        holes = round.holes.map { hole ->
            HoleResultRow(
                holeRef = hole.holeRef,
                strokes = hole.strokes,
                putts = hole.putts,
                penalties = hole.penalties,
                shots = hole.shots.map { shot ->
                    ShotRow(
                        strokeNumber = shot.strokeNumber,
                        clubName = (bag.find(shot.clubId) ?: ClubBag.Default.find(shot.clubId)).let { club ->
                            // A swing other than a full one follows the club's name, when the club still has it.
                            listOfNotNull(club?.name ?: shot.clubId, club?.swing(shot.swingId)?.name).joinToString(" · ")
                        },
                        distanceYards = shot.distanceYards,
                        rating = shot.rating,
                    )
                },
            )
        },
    )
}
