package com.justneel.golfrangefinder.phone.scorecard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.round.session.RoundSession
import com.justneel.golfrangefinder.shared.round.RoundState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject
import kotlin.math.roundToInt

enum class HoleStatus { Played, Current, Upcoming }

data class ScorecardRow(
    val holeRef: Int,
    val yards: Int,
    /** Null when neither the scorecard nor the map gives this hole's par. */
    val par: Int?,
    /** Null until the hole is saved. */
    val putts: Int?,
    /** Null until the hole is saved. */
    val strokes: Int?,
    val status: HoleStatus,
)

data class ScorecardViewState(
    val loading: Boolean = true,
    val hasRound: Boolean = false,
    val courseName: String? = null,
    /** The holes in the order they're played. */
    val rows: List<ScorecardRow> = emptyList(),
    /** Strokes on the holes saved so far. */
    val strokes: Int = 0,
    val putts: Int = 0,
    /** Strokes over par on the holes saved so far, negative when under par. Null when a saved hole has no known par. */
    val scoreToPar: Int? = 0,
    val holesPlayed: Int = 0,
    /** Set when the round is saved, so the screen can move on. */
    val finishedRoundId: String? = null,
    /** Set when the player ended the round without saving it, so the screen can leave. */
    val roundDiscarded: Boolean = false,
)

/** Turns the round in [RoundSession] into the live scorecard. */
@HiltViewModel
class ScorecardViewModel @Inject constructor(
    private val session: RoundSession,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(ScorecardViewState())
    val uiState: StateFlow<ScorecardViewState> = uiStateFlow.asStateFlow()

    init {
        session.state.onEach { publish() }.launchIn(viewModelScope)
    }

    /** Ends the round and saves it to the round history. */
    fun onEndRound() = session.endRound()

    /** Ends the round and drops it. */
    fun onDiscardRound() = session.discardRound()

    /** Called once the screen has moved on from a finished or discarded round. */
    fun onFinishedHandled() = session.acknowledgeFinished()

    private fun publish() {
        val sessionState = session.state.value
        val round = sessionState.round
        if (round == null) {
            uiStateFlow.value = ScorecardViewState(loading = false, hasRound = false, finishedRoundId = sessionState.finishedRoundId, roundDiscarded = sessionState.roundDiscarded)
            return
        }
        val saved = round.completedHoles.associateBy { it.holeRef }
        val rows = round.holes.map { hole ->
            val score = saved[hole.ref]
            ScorecardRow(
                holeRef = hole.ref,
                yards = hole.lengthYards.roundToInt(),
                par = hole.par,
                putts = score?.putts,
                strokes = score?.strokes,
                status = when {
                    score != null -> HoleStatus.Played
                    isBeingPlayed(round, hole.ref) -> HoleStatus.Current
                    else -> HoleStatus.Upcoming
                },
            )
        }
        val played = rows.filter { it.status == HoleStatus.Played }
        uiStateFlow.value = ScorecardViewState(
            loading = false,
            hasRound = true,
            courseName = round.course.name,
            rows = rows,
            strokes = played.sumOf { it.strokes ?: 0 },
            putts = played.sumOf { it.putts ?: 0 },
            scoreToPar = if (played.any { it.par == null }) null else played.sumOf { (it.strokes ?: 0) - (it.par ?: 0) },
            holesPlayed = played.size,
            finishedRoundId = sessionState.finishedRoundId,
        )
    }

    /** The hole is being played until it's saved. Once it is, the next hole starts when the player moves on. */
    private fun isBeingPlayed(round: RoundState, holeRef: Int) =
        round.currentHole.ref == holeRef && !round.complete
}
