package com.maphack.doublebogey.phone.rounddetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maphack.doublebogey.phone.Async
import com.maphack.doublebogey.phone.Fail
import com.maphack.doublebogey.phone.Loading
import com.maphack.doublebogey.phone.RoundDetailRoute
import com.maphack.doublebogey.phone.Success
import com.maphack.doublebogey.phone.Uninitialized
import com.maphack.doublebogey.phone.data.health.ExerciseResults
import com.maphack.doublebogey.phone.data.round.RoundRepository
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.shared.handicap.Handicap
import com.maphack.doublebogey.shared.round.Round
import com.maphack.doublebogey.shared.round.ShotRating
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HoleResultRow(
    val holeRef: Int,
    /** Null when neither the scorecard nor the map gave the hole's par. */
    val par: Int?,
    val strokes: Int,
    /** What the hole counts for in an adjusted score, when that's less than [strokes]. Null when the hole isn't capped. */
    val cappedStrokes: Int? = null,
)

data class RoundDetail(
    val roundId: String,
    val courseName: String?,
    val totalStrokes: Int,
    val holes: List<HoleResultRow>,
    /** The round's score with every hole capped at par plus [maxOverPar]. */
    val adjustedStrokes: Int = totalStrokes,
    val maxOverPar: Int = Handicap.DEFAULT_MAX_OVER_PAR,
    /** The handicap differential, or null when the round can't count toward a handicap. */
    val differential: Double? = null,
    /** True when [differential] is for 9 holes, because the round was a 9-hole course. */
    val nineHole: Boolean = false,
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
    private val appSettings: AppSettingsRepository,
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
                toDetail(round, appSettings.settings.first().maxScoreOverPar)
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

    private fun toDetail(round: Round, maxOverPar: Int) = RoundDetail(
        roundId = round.id,
        courseName = round.courseName,
        totalStrokes = round.totalStrokes,
        holes = round.holes.map { hole ->
            val counted = Handicap.adjustedStrokes(hole, maxOverPar)
            HoleResultRow(hole.holeRef, hole.par, hole.strokes, cappedStrokes = counted.takeIf { it < hole.strokes })
        },
        adjustedStrokes = Handicap.adjustedGross(round, maxOverPar),
        maxOverPar = maxOverPar,
        differential = Handicap.differential(round, maxOverPar),
        nineHole = Handicap.isNineHole(round),
    )
}
