package com.maphack.doublebogey.wear.round

import com.maphack.doublebogey.wear.start.LoadingUI
import com.maphack.doublebogey.wear.BuildConfig
import com.maphack.doublebogey.wear.debug.DebugLog
import com.maphack.doublebogey.wear.debug.DebugLogUI
import com.maphack.doublebogey.wear.debug.DebugUi
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.maphack.doublebogey.wear.R
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What is on top of the pages. */
private enum class Overlay { None, Save, Penalty, DebugLog }

/** The pages, left to right: the holes, the map, and the actions. The map is the page the round opens on. */
private const val PAGE_HOLES = 0
private const val PAGE_MAP = 1
private const val PAGE_ACTIONS = 2
private const val PAGE_COUNT = 3

/** The dimming over the map behind the holes and the actions pages. */
private val PAGE_SCRIM = Color.Black.copy(alpha = 0.72f)

/** How long the walk to a tee takes to fade into the hole's map. */
private const val WALK_TO_HOLE_FADE_MS = 700

/**
 * Hosts every screen of a round, choosing one from the state. The home screen swipes: the holes to the left, the map or the
 * walk to the next tee in the middle, and the actions to the right. The shot confirmation and the saving of a hole take over
 * the screen.
 */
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
        // With the phone's Keep the watch screen on, the screen stays on as long as a round is open.
        val view = LocalView.current
        val keepScreenOn = state.keepScreenOn && !state.loading && !state.roundComplete
        DisposableEffect(view, keepScreenOn) {
            view.keepScreenOn = keepScreenOn
            onDispose { view.keepScreenOn = false }
        }
        // The screen on top of the pages. A hole whose score is being fixed is [editing].
        var overlay by remember { mutableStateOf(Overlay.None) }
        var editing by remember { mutableStateOf<Int?>(null) }
        // Finishing the tracking asks first, so a stray tap doesn't end the shot in the wrong place.
        var confirmingFinish by remember { mutableStateOf(false) }
        val confirm = state.confirm
        // The pages' state is kept here, so it survives a shot confirmation or the saving of a hole taking over the screen.
        val pagerState = rememberPagerState(initialPage = PAGE_MAP) { PAGE_COUNT }
        val scope = rememberCoroutineScope()
        val mapController = rememberHoleMapController(state, viewModel::onTargetChanged)
        fun showMap() {
            scope.launch { pagerState.animateScrollToPage(PAGE_MAP) }
        }
        DebugUi.Provide("roundScreen") {
            buildJsonObject {
                put("page", when (pagerState.currentPage) { PAGE_HOLES -> "holes"; PAGE_ACTIONS -> "actions"; else -> "map" })
                put("pageOffsetFraction", pagerState.currentPageOffsetFraction)
                put("overlay", overlay.name)
                put("editingHole", editing)
                put("confirmingFinish", confirmingFinish)
            }
        }
        // Where the player is in the screens, for the debug log: which page they swiped to and which screen is on top.
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.collect { page ->
                DebugLog.log("Watch UI") { "page: ${when (page) { PAGE_HOLES -> "holes"; PAGE_ACTIONS -> "actions"; else -> "map" }} | ${state.screenSummary}" }
            }
        }
        LaunchedEffect(overlay) { if (overlay != Overlay.None) DebugLog.log("Watch UI") { "screen on top: ${overlay.name} | ${state.screenSummary}" } }
        LaunchedEffect(editing) { editing?.let { hole -> DebugLog.log("Watch UI") { "fixing the score of hole $hole" } } }
        LaunchedEffect(confirmingFinish) { if (confirmingFinish) DebugLog.log("Watch UI") { "asked to confirm Finish tracking" } }

        // Saving the hole moves to the next one, so the saving screen is done, and the map is what to look at.
        LaunchedEffect(state.holeRef) {
            if (overlay == Overlay.Save) overlay = Overlay.None
            pagerState.scrollToPage(PAGE_MAP)
        }

        AlertDialog(
            visible = confirmingFinish && state.canMarkBall,
            onDismissRequest = { confirmingFinish = false },
            title = { Text(stringResource(R.string.finish_tracking_title)) },
            text = { Text(stringResource(R.string.finish_tracking_message)) },
            confirmButton = {
                AlertDialogDefaults.ConfirmButton(onClick = {
                    confirmingFinish = false
                    viewModel.onBallHere()
                    showMap()
                })
            },
            dismissButton = { AlertDialogDefaults.DismissButton(onClick = { confirmingFinish = false }) },
        )

        when {
            // A round the phone ended closes out whatever is on screen. Nothing is asked of the player.
            state.roundComplete -> Box(Modifier.fillMaxSize())
            state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(state.error) }
            state.loading -> LoadingUI().Content()
            confirm != null && confirm.step == ConfirmStep.Club -> ClubPickerUI(confirm, viewModel::onClubSelected, viewModel::onNotAShot)
            confirm != null && confirm.step == ConfirmStep.Swing -> SwingPickerUI(confirm, viewModel::onSwingSelected, viewModel::onBackToClubs)
            confirm != null && !confirm.rateHits -> ConfirmShotUI(confirm, onSave = { viewModel.onShotRated(com.maphack.doublebogey.shared.round.ShotRating.Good) }, onBack = viewModel::onBackToClubs)
            confirm != null -> RatingUI(confirm, viewModel::onShotRated, viewModel::onBackToClubs)
            editing != null -> {
                val row = state.scorecard.firstOrNull { it.holeRef == editing }
                BackHandler { editing = null }
                if (row == null) {
                    editing = null
                } else {
                    ScoreCountersUI(
                        key = row.holeRef,
                        title = if (row.par != null) stringResource(R.string.hole_and_par, row.holeRef, row.par) else stringResource(R.string.hole_number, row.holeRef),
                        initialShots = row.shots ?: 0,
                        initialPutts = row.putts ?: state.puttSuggestion,
                        initialPenalties = row.penalties,
                        onSave = { shots, putts, penalties ->
                            viewModel.onEditScore(row.holeRef, shots, putts, penalties)
                            editing = null
                        },
                    )
                }
            }
            // The screen that saves the hole opens when the player asks for it, never on its own. Back returns to the map.
            overlay == Overlay.DebugLog -> DebugLogUI(onBack = { overlay = Overlay.None }).Content()
            overlay == Overlay.Save -> {
                BackHandler { overlay = Overlay.None }
                GreenUI(state.holeRef, state.holePar, state.shots, state.puttSuggestion, state.untrackedShots, state.penaltyStrokes, onSave = viewModel::onPuttsConfirmed)
            }
            overlay == Overlay.Penalty -> {
                BackHandler { overlay = Overlay.None }
                PenaltyUI(onAdd = { count ->
                    viewModel.onAddPenaltyStrokes(count)
                    overlay = Overlay.None
                    // They show on the map, so that is where the player goes.
                    showMap()
                })
            }
            else -> {
                // Back from the holes or the actions goes to the map. From the map it leaves, as usual.
                BackHandler(enabled = pagerState.currentPage != PAGE_MAP) { showMap() }
                // The map is under the pages and stays put. The holes and the actions are dimmed pages that slide over it, and the
                // map page itself is transparent, with the list, the time and the buttons over the map.
                Box(Modifier.fillMaxSize()) {
                    MapLayer(state, mapController)
                    HorizontalPagerScaffold(pagerState) {
                        HorizontalPager(pagerState, Modifier.fillMaxSize()) { page ->
                            when (page) {
                                PAGE_HOLES -> Box(Modifier.fillMaxSize().background(PAGE_SCRIM)) {
                                    HolesPageUI(state.scorecard, timeText = {}, onSelect = { row ->
                                        when (row.status) {
                                            // The hole in play and the ones to come: make it the hole in play, and show its map.
                                            RowStatus.Current, RowStatus.Upcoming -> {
                                                if (row.status == RowStatus.Upcoming) viewModel.onGoToHole(row.holeRef)
                                                showMap()
                                            }
                                            // An earlier hole keeps the round where it is: its score is fixed, or entered if skipped.
                                            RowStatus.Played, RowStatus.Skipped -> editing = row.holeRef
                                        }
                                    })
                                }
                                PAGE_ACTIONS -> Box(Modifier.fillMaxSize().background(PAGE_SCRIM)) {
                                    ActionsPageUI(
                                        RoundActions(
                                            // Only while the map is still guiding the player to the tee.
                                            onAtTee = {
                                                viewModel.onAtTee()
                                                showMap()
                                            }.takeIf { state.nextTee != null },
                                            onAddShot = {
                                                viewModel.onAddShot()
                                                showMap()
                                            },
                                            onAddUntrackedShot = {
                                                viewModel.onAddUntrackedShot()
                                                showMap()
                                            },
                                            onAddPenalty = {
                                                DebugLog.log("Watch UI") { "player: opened Add penalty strokes" }
                                                overlay = Overlay.Penalty
                                            },
                                            onSaveScore = {
                                                viewModel.onMarkOnGreen()
                                                overlay = Overlay.Save
                                            },
                                            onFinishTracking = {
                                                DebugLog.log("Watch UI") { "player: tapped Finish tracking (actions page) | ${state.screenSummary}" }
                                                confirmingFinish = true
                                            }.takeIf { state.canMarkBall },
                                            onOpenDebugLog = { overlay = Overlay.DebugLog }.takeIf { BuildConfig.DEBUG },
                                        ),
                                        timeText = {},
                                    )
                                }
                                else -> MapOverlay(
                                    state, mapController,
                                    onSaveHole = {
                                        DebugLog.log("Watch UI") { "player: tapped Save hole (on the map) | ${state.screenSummary}" }
                                        overlay = Overlay.Save
                                    },
                                    onFinishTracking = {
                                        DebugLog.log("Watch UI") { "player: tapped Finish tracking (on the map) | ${state.screenSummary}" }
                                        confirmingFinish = true
                                    },
                                )
                            }
                        }
                    }
                    // One clock for every page. It stays at the top as the pages slide.
                    TimeText()
                }
            }
        }
    }

    /** The map under the pages: the way to the tee of the hole being played, until the player gets there, and then the hole's map. */
    @Composable
    private fun MapLayer(state: RoundViewState, controller: HoleMapController) {
        // When the player reaches the tee, the walk gives way to the hole's map by fading, not by a cut.
        var lastTee by remember { mutableStateOf(state.nextTee) }
        state.nextTee?.let { lastTee = it }
        Crossfade(targetState = state.nextTee != null, animationSpec = tween(WALK_TO_HOLE_FADE_MS), label = "walk") { walking ->
            val tee = lastTee
            if (walking && tee != null) {
                NextTeeMapLayer(tee, state.imagery, state.backdrop, state.unit)
            } else {
                HoleMapLayer(state, state.scene, controller)
            }
        }
    }

    /** The map page: transparent, with the walk's or the hole's list, time and buttons over the map. */
    @Composable
    private fun MapOverlay(state: RoundViewState, controller: HoleMapController, onSaveHole: () -> Unit, onFinishTracking: () -> Unit) {
        var lastTee by remember { mutableStateOf(state.nextTee) }
        state.nextTee?.let { lastTee = it }
        Crossfade(targetState = state.nextTee != null, animationSpec = tween(WALK_TO_HOLE_FADE_MS), label = "walkOverlay") { walking ->
            val tee = lastTee
            if (walking && tee != null) {
                NextTeeOverlay(tee, showTime = false)
            } else {
                HoleOverlay(
                    state, state.scene, controller,
                    onTargetChanged = viewModel::onTargetChanged, onSaveHole = onSaveHole, onFinishTracking = onFinishTracking,
                    showTime = false,
                )
            }
        }
    }
}
