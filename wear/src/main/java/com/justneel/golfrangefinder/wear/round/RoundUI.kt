package com.justneel.golfrangefinder.wear.round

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
        var menuOpen by remember { mutableStateOf(false) }
        val confirm = state.confirm

        when {
            state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(state.error) }
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.loading)) }
            confirm != null && confirm.step == ConfirmStep.Club -> ClubPickerUI(confirm, viewModel::onClubSelected, viewModel::onNotAShot)
            confirm != null -> RatingUI(confirm, viewModel::onShotRated, viewModel::onBackToClubs)
            menuOpen -> RoundMenuUI(menuActions(state), onClose = { menuOpen = false })
            state.phase == HolePhase.OnGreen -> GreenUI(state.holeRef, state.shots, state.puttSuggestion, viewModel::onPuttsConfirmed)
            state.phase == HolePhase.HoleComplete -> {
                val nextTee = state.nextTee
                if (nextTee != null) {
                    NextTeeUI(nextTee, state.nextImagery, onOpenMenu = { menuOpen = true })
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.waiting_for_gps)) }
                }
            }
            else -> HoleUI(state, state.scene, onOpenMenu = { menuOpen = true })
        }
    }

    private fun menuActions(state: RoundViewState) = RoundMenuActions(
        holeComplete = state.phase == HolePhase.HoleComplete,
        onAddShot = viewModel::onAddShot,
        onOnGreen = viewModel::onMarkOnGreen,
        onStartNextHole = viewModel::onStartNextHole,
        onEndRound = viewModel::onEndRound,
        simulation = if (state.simulationEnabled) {
            SimulationActions(
                onHit150 = { viewModel.simulateHit(150) },
                onHit250 = { viewModel.simulateHit(250) },
                onWalkToGreen = viewModel::simulateWalkToGreen,
                onWalkToNextTee = viewModel::simulateWalkToNextTee,
            )
        } else {
            null
        },
    )
}
