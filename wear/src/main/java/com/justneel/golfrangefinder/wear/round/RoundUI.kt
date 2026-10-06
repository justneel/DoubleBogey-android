package com.justneel.golfrangefinder.wear.round

import com.justneel.golfrangefinder.wear.BuildConfig
import com.justneel.golfrangefinder.wear.debug.DebugLogUI
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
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
import com.justneel.golfrangefinder.wear.R

/** What is on top of the map. */
private enum class Overlay { None, Menu, Scorecard, Save, DebugLog }

/** How long the walk to a tee takes to fade into the hole's map. */
private const val WALK_TO_HOLE_FADE_MS = 700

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
        // Saving the hole moves to the next one, so the saving screen and the editing of another hole are done.
        LaunchedEffect(state.holeRef) {
            if (overlay == Overlay.Save) overlay = Overlay.None
        }

        when {
            // A round the phone ended closes out whatever is on screen. Nothing is asked of the player.
            state.roundComplete -> Box(Modifier.fillMaxSize())
            state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(state.error) }
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.loading)) }
            confirm != null && confirm.step == ConfirmStep.Club -> ClubPickerUI(confirm, viewModel::onClubSelected, viewModel::onNotAShot)
            confirm != null -> RatingUI(confirm, viewModel::onShotRated, viewModel::onBackToClubs)
            overlay == Overlay.Menu -> RoundMenuUI(
                menuActions(
                    state,
                    onScorecard = { overlay = Overlay.Scorecard },
                    onOpenDebugLog = { overlay = Overlay.DebugLog },
                    onSaveScore = {
                        viewModel.onMarkOnGreen()
                        overlay = Overlay.Save
                    },
                ),
                onClose = { overlay = Overlay.None },
            )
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
            // The screen that saves the hole opens when the player asks for it, never on its own. Back returns to the map.
            overlay == Overlay.DebugLog -> DebugLogUI(onBack = { overlay = Overlay.None }).Content()
            overlay == Overlay.Save -> {
                BackHandler { overlay = Overlay.None }
                GreenUI(state.holeRef, state.holePar, state.shots, state.puttSuggestion, viewModel::onPuttsConfirmed)
            }
            // The way to the tee of the hole being played, until the player gets there.
            else -> {
                // When the player reaches the tee, the walk gives way to the hole's map by fading, not by a cut.
                var lastTee by remember { mutableStateOf(state.nextTee) }
                state.nextTee?.let { lastTee = it }
                Crossfade(targetState = state.nextTee != null, animationSpec = tween(WALK_TO_HOLE_FADE_MS), label = "walk") { walking ->
                    val tee = lastTee
                    if (walking && tee != null) {
                        NextTeeUI(tee, state.imagery, state.backdrop, onOpenMenu = { overlay = Overlay.Menu })
                    } else {
                        HoleUI(
                            state, state.scene, onOpenMenu = { overlay = Overlay.Menu },
                            onTargetChanged = viewModel::onTargetChanged, onSaveHole = { overlay = Overlay.Save },
                        )
                    }
                }
            }
        }
    }

    private fun menuActions(state: RoundViewState, onScorecard: () -> Unit, onSaveScore: () -> Unit, onOpenDebugLog: () -> Unit) = RoundMenuActions(
        onAddShot = viewModel::onAddShot,
        onOnGreen = onSaveScore,
        onNextHole = viewModel::onNextHole.takeIf { state.canSkipHole },
        onOpenScorecard = onScorecard,
        onOpenDebugLog = onOpenDebugLog.takeIf { BuildConfig.DEBUG },
        onBallHere = viewModel::onBallHere.takeIf { state.canMarkBall },
    )
}
