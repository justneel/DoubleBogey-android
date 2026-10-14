package com.justneel.golfrangefinder.phone.summary

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.RoundSummaryRoute
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.health.ExerciseResults
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.round.Round
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class SummaryHole(val holeRef: Int, val par: Int?, val strokes: Int)

data class LongestShot(val yards: Int, val clubName: String, val holeRef: Int)

data class ClubUse(val clubName: String, val shots: Int, val averageYards: Int?)

data class RoundSummaryViewState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val roundId: String = "",
    val courseName: String? = null,
    val startedAtMs: Long = 0L,
    val durationMinutes: Int? = null,
    val strokes: Int = 0,
    /** Strokes over par, or null if the pars weren't saved with the round. */
    val scoreToPar: Int? = null,
    val holes: List<SummaryHole> = emptyList(),
    val putts: Int = 0,
    val longest: LongestShot? = null,
    /** The clubs used most, most shots first. */
    val clubs: List<ClubUse> = emptyList(),
    /** What the watch measured, when the round was recorded as exercise and the watch has sent it. */
    val exercise: ExerciseSummary? = null,
) {
    /** Holes played in par or better, which the summary celebrates. */
    val parsOrBetter: Int get() = holes.count { it.par != null && it.strokes <= it.par }

    val puttsPerHole: Double get() = if (holes.isEmpty()) 0.0 else putts.toDouble() / holes.size
}

/** Turns a finished round from the history into the summary shown when it ends. */
@HiltViewModel
class RoundSummaryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val roundRepository: RoundRepository,
    private val clubBagRepository: ClubBagRepository,
    private val exerciseResults: ExerciseResults,
) : ViewModel() {

    // Type-safe navigation stores each route argument in the SavedStateHandle under its property name.
    private val roundId: String = checkNotNull(savedStateHandle[RoundSummaryRoute::roundId.name])

    private val uiStateFlow = MutableStateFlow(RoundSummaryViewState())
    val uiState: StateFlow<RoundSummaryViewState> = uiStateFlow.asStateFlow()

    init {
        viewModelScope.launch {
            val round = runCatching { roundRepository.get(roundId) }.getOrNull()
            val bag = runCatching { clubBagRepository.bag.first() }.getOrDefault(ClubBag.Default)
            uiStateFlow.update { if (round == null) it.copy(loading = false, notFound = true) else toState(round, bag).copy(exercise = it.exercise) }
        }
        // The watch sends what it measured a little after the round ends, so this can arrive after the rest.
        viewModelScope.launch {
            exerciseResults.observe(roundId).collect { exercise -> uiStateFlow.update { it.copy(exercise = exercise?.takeIf { e -> e.hasStats }) } }
        }
    }

    private fun toState(round: Round, bag: ClubBag): RoundSummaryViewState {
        fun clubName(id: String) = (bag.find(id) ?: ClubBag.Default.find(id))?.name ?: id
        val shots = round.allShots
        val longest = shots.filter { it.measuredDistanceYards != null }.maxByOrNull { it.measuredDistanceYards!! }
        return RoundSummaryViewState(
            loading = false,
            roundId = round.id,
            courseName = round.courseName,
            startedAtMs = round.startedAtMs,
            // A round under a minute long has no duration worth showing.
            durationMinutes = round.finishedAtMs?.let { ((it - round.startedAtMs) / 60_000L).toInt() }?.takeIf { it >= 1 },
            strokes = round.totalStrokes,
            scoreToPar = round.scoreToPar,
            holes = round.holes.map { SummaryHole(it.holeRef, it.par, it.strokes) },
            putts = round.totalPutts,
            longest = longest?.let { LongestShot(it.measuredDistanceYards!!, clubName(it.clubId), it.holeRef) },
            clubs = shots.groupBy { it.clubId }
                .map { (id, used) ->
                    ClubUse(clubName(id), used.size, used.mapNotNull { it.measuredDistanceYards }.takeIf { it.isNotEmpty() }?.average()?.roundToInt())
                }
                .sortedByDescending { it.shots }
                .take(MAX_CLUBS_SHOWN),
        )
    }

    private companion object {
        const val MAX_CLUBS_SHOWN = 4
    }
}
