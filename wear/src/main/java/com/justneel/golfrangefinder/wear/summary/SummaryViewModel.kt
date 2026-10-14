package com.justneel.golfrangefinder.wear.summary

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.wear.data.exercise.ExerciseResults
import com.justneel.golfrangefinder.wear.Routes
import com.justneel.golfrangefinder.wear.data.round.RoundRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SummaryViewState(
    val loading: Boolean = true,
    val round: Round? = null,
    /** What the watch measured, when the round was recorded as exercise. */
    val exercise: ExerciseSummary? = null,
) {
    /** Holes played in par or better, which the summary celebrates. */
    val parsOrBetter: Int get() = round?.holes.orEmpty().count { it.par != null && it.strokes <= it.par!! }
}

@HiltViewModel
class SummaryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    roundRepository: RoundRepository,
    exerciseResults: ExerciseResults,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(SummaryViewState())
    val uiState: StateFlow<SummaryViewState> = uiStateFlow.asStateFlow()

    init {
        val roundId: String = checkNotNull(savedStateHandle[Routes.ARG_ROUND_ID])
        viewModelScope.launch {
            val round = roundRepository.get(roundId)
            val exercise = exerciseResults.get(roundId)?.takeIf { it.hasStats }
            uiStateFlow.update { it.copy(loading = false, round = round, exercise = exercise) }
        }
    }
}
