package com.justneel.golfrangefinder.wear.round

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.shared.round.HolePhase
import com.justneel.golfrangefinder.wear.R

/** What is on top of the map. */
private enum class Overlay { None, Menu, Scorecard }

/** Hosts every screen of a round, choosing one from the state: map, confirmation, green, or walk to the next tee. */
class RoundUI(
    private val viewModel: RoundViewModel,
    private val onRoundFinished: (roundId: String) -> Unit,
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: RoundViewState) {
        LaunchedEffect(state.finishedRoundId) {
            state.finishedRoundId?.let {
                onRoundFinished(it)
                viewModel.onSummaryShown()
            }
        }
        // The screen on top of the map, for the menu and the scorecard. A hole whose score is being fixed is [editing].
        var overlay by remember { mutableStateOf(Overlay.None) }
        var editing by remember { mutableStateOf<Int?>(null) }
        val confirm = state.confirm

        when {
            state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(state.error) }
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.loading)) }
            confirm != null && confirm.step == ConfirmStep.Club -> ClubPickerUI(confirm, viewModel::onClubSelected, viewModel::onNotAShot)
            confirm != null -> RatingUI(confirm, viewModel::onShotRated, viewModel::onBackToClubs)
            overlay == Overlay.Menu -> RoundMenuUI(menuActions(state, onScorecard = { overlay = Overlay.Scorecard }), onClose = { overlay = Overlay.None })
            overlay == Overlay.Scorecard && editing != null -> {
                val row = state.scorecard.firstOrNull { it.holeRef == editing }
                BackHandler { editing = null }
                if (row == null) {
                    editing = null
                } else {
                    ScoreCountersUI(
                        key = row.holeRef,
                        title = stringResource(R.string.hole_and_par, row.holeRef, row.par),
                        initialShots = row.shots ?: 0,
                        initialPutts = row.putts ?: state.puttSuggestion,
                        onSave = { shots, putts ->
                            viewModel.onEditScore(row.holeRef, shots, putts)
                            editing = null
                        },
                    )
                }
            }
            overlay == Overlay.Scorecard -> ScorecardUI(state.scorecard, onEdit = { editing = it }, onClose = { overlay = Overlay.None })
            state.phase == HolePhase.OnGreen -> GreenUI(state.holeRef, state.holePar, state.shots, state.puttSuggestion, viewModel::onPuttsConfirmed)
            // The way to the tee of the hole being played, until the player gets there.
            state.nextTee != null -> NextTeeUI(state.nextTee, state.imagery, state.backdrop, onOpenMenu = { overlay = Overlay.Menu })
            else -> HoleUI(state, state.scene, onOpenMenu = { overlay = Overlay.Menu })
        }
    }

    private fun menuActions(state: RoundViewState, onScorecard: () -> Unit) = RoundMenuActions(
        onAddShot = viewModel::onAddShot,
        onOnGreen = viewModel::onMarkOnGreen,
        onNextHole = viewModel::onNextHole.takeIf { state.canSkipHole },
        onOpenScorecard = onScorecard,
        simulation = if (state.simulationEnabled) {
            SimulationActions(
                onHit150 = { viewModel.simulateHit(150) },
                onHit250 = { viewModel.simulateHit(250) },
                onWalkToGreen = viewModel::simulateWalkToGreen,
                onWalkToTee = viewModel::simulateWalkToTee,
            )
        } else {
            null
        },
    )
}
