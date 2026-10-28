package com.maphack.doublebogey.phone.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maphack.doublebogey.phone.data.round.RoundRepository
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.phone.round.session.RoundSession
import com.maphack.doublebogey.phone.sync.WatchConnection
import com.maphack.doublebogey.shared.handicap.Handicap
import com.maphack.doublebogey.shared.handicap.HandicapIndex
import com.maphack.doublebogey.shared.round.Round
import com.maphack.doublebogey.shared.round.RoundEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

/** The round under way: what's been saved so far, and the hole being played. */
data class LiveRound(
    val courseName: String?,
    val holeRef: Int,
    /** Null when neither the scorecard nor the map gives the hole's par. */
    val par: Int?,
    val holesDone: Int,
    val strokes: Int,
    val putts: Int,
    /** Strokes against par over the saved holes, or null when the card has no pars. */
    val scoreToPar: Int?,
)

data class RecentRound(
    val id: String,
    val courseName: String?,
    val startedAtMs: Long,
    val holes: Int,
    val strokes: Int,
    val putts: Int,
    val scoreToPar: Int?,
)

data class HomeStats(
    /** The average strokes of the last five rounds. */
    val averageStrokes: Double?,
    val bestStrokes: Int?,
    val bestToPar: Int?,
    val roundsThisYear: Int,
)

/** The handicap index, or how far the player is from having one. */
data class HandicapState(
    /** Null until [Handicap.MIN_ROUNDS] rounds count. */
    val index: HandicapIndex?,
    /** How many rounds it has to go on: each round that counts, with two 9-hole rounds as one. */
    val countingRounds: Int,
)

data class HomeViewState(
    val loading: Boolean = true,
    /** 0 to 23, for the greeting. */
    val hourOfDay: Int = 9,
    val liveRound: LiveRound? = null,
    val watchConnected: Boolean = false,
    /** False when the player turned off the watch in Settings. */
    val watchEnabled: Boolean = true,
    val stats: HomeStats? = null,
    val handicap: HandicapState? = null,
    val recentRounds: List<RecentRound> = emptyList(),
    /** Set when the round is saved, so the screen can show its summary. */
    val finishedRoundId: String? = null,
    /** Set when the player ended the round without saving it. */
    val roundDiscarded: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val session: RoundSession,
    private val roundRepository: RoundRepository,
    private val watchConnection: WatchConnection,
    private val appSettings: AppSettingsRepository,
) : ViewModel() {

    private var rounds: List<Round> = emptyList()
    private var maxScoreOverPar = Handicap.DEFAULT_MAX_OVER_PAR

    private val uiStateFlow = MutableStateFlow(HomeViewState(hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)))
    val uiState: StateFlow<HomeViewState> = uiStateFlow.asStateFlow()

    init {
        viewModelScope.launch {
            // A round saved on the phone is picked up after the app was closed.
            session.resume()
            session.state.onEach { state ->
                val round = state.round
                uiStateFlow.update {
                    it.copy(
                        finishedRoundId = state.finishedRoundId,
                        roundDiscarded = state.roundDiscarded,
                        liveRound = round?.let { r ->
                            val done = RoundEngine.toRound(r, finishedAtMs = null)
                            LiveRound(
                                courseName = r.course.name, holeRef = r.currentHole.ref, par = r.currentHole.par,
                                holesDone = done.holes.size, strokes = done.totalStrokes, putts = done.totalPutts, scoreToPar = done.scoreToPar,
                            )
                        },
                    )
                }
                // A finished round joins the history.
                if (round == null) loadHistory()
            }.launchIn(this)
            appSettings.settings.onEach { s ->
                maxScoreOverPar = s.maxScoreOverPar
                uiStateFlow.update { it.copy(watchEnabled = s.watchEnabled, handicap = handicapOf(rounds)) }
            }.launchIn(this)
            watchConnection.connected().onEach { connected -> uiStateFlow.update { it.copy(watchConnected = connected) } }.launchIn(this)
        }
        loadHistory()
    }

    /** Ends the round under way and saves it. Holes already saved are kept. */
    fun endRound() = session.endRound()

    /** Ends the round under way and drops it. */
    fun discardRound() = session.discardRound()

    /** Called once the screen has shown the finished or discarded round. */
    fun onFinishedHandled() = session.acknowledgeFinished()

    /** Reads the round history again, such as after a round was deleted from its detail screen. */
    fun refreshHistory() = loadHistory()

    private fun loadHistory() {
        viewModelScope.launch {
            rounds = runCatching { roundRepository.all() }.getOrDefault(emptyList()).filter { it.holes.isNotEmpty() }.sortedByDescending { it.startedAtMs }
            uiStateFlow.update {
                it.copy(loading = false, stats = statsOf(rounds), handicap = handicapOf(rounds), recentRounds = rounds.take(RECENT_COUNT).map(::recent))
            }
        }
    }

    private fun recent(r: Round) = RecentRound(r.id, r.courseName, r.startedAtMs, r.holes.size, r.totalStrokes, r.totalPutts, r.scoreToPar)

    private fun handicapOf(rounds: List<Round>): HandicapState? {
        if (rounds.isEmpty()) return null
        return HandicapState(Handicap.index(rounds, maxScoreOverPar), Handicap.differentialCount(rounds, maxScoreOverPar))
    }

    private fun statsOf(rounds: List<Round>): HomeStats? {
        if (rounds.isEmpty()) return null
        val year = Calendar.getInstance().get(Calendar.YEAR)
        val best = rounds.minByOrNull { it.totalStrokes }
        return HomeStats(
            averageStrokes = rounds.take(AVERAGE_OF).map { it.totalStrokes }.average(),
            bestStrokes = best?.totalStrokes,
            bestToPar = best?.scoreToPar,
            roundsThisYear = rounds.count { Calendar.getInstance().apply { timeInMillis = it.startedAtMs }.get(Calendar.YEAR) == year },
        )
    }

    private companion object {
        const val RECENT_COUNT = 3
        const val AVERAGE_OF = 5
    }
}
