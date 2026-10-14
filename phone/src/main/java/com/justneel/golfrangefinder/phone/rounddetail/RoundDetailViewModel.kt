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
import com.justneel.golfrangefinder.phone.data.health.ExerciseResults
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.ShotRating
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HoleResultRow(
    val holeRef: Int,
    /** Null when neither the scorecard nor the map gave the hole's par. */
    val par: Int?,
    val strokes: Int,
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
                toDetail(round)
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

    private fun toDetail(round: Round) = RoundDetail(
        roundId = round.id,
        courseName = round.courseName,
        totalStrokes = round.totalStrokes,
        holes = round.holes.map { HoleResultRow(it.holeRef, it.par, it.strokes) },
    )
}
