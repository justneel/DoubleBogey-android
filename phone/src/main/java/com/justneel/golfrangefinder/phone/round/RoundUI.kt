package com.justneel.golfrangefinder.phone.round

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.holemap.HoleMap
import com.justneel.golfrangefinder.holemap.MapMeasure
import com.justneel.golfrangefinder.holemap.ShotMarker
import com.justneel.golfrangefinder.holemap.WalkMap
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.shared.round.HolePhase
import com.justneel.golfrangefinder.shared.scene.HoleLayout
import com.justneel.golfrangefinder.shared.geo.Geo
import com.justneel.golfrangefinder.shared.scene.MapView
import com.justneel.golfrangefinder.shared.scene.SceneFrame
import com.justneel.golfrangefinder.shared.scene.WalkLayout
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The screen for a round in progress: the hole map, with the controls for the shots and putts over it. The map is
 * the same one the watch draws, laid out for the phone's screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
class RoundUI(
    private val viewModel: RoundViewModel,
    private val onLeave: () -> Unit,
    private val onFinished: (roundId: String) -> Unit,
    private val onOpenScorecard: () -> Unit = {},
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        LocationPermission(onGranted = viewModel::startLocationUpdates)
        LaunchedEffect(state.finishedRoundId) {
            state.finishedRoundId?.let {
                onFinished(it)
                viewModel.onFinishedHandled()
            }
        }
        Content(state)
    }

    @Composable
    fun Content(state: RoundViewState) {
        Box(Modifier.fillMaxSize().background(GolfColors.Rough)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = GolfColors.Green)
                !state.hasRound -> NoRound()
                else -> HoleScreen(state)
            }
        }
    }

    @Composable
    private fun NoRound() {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(stringResource(R.string.no_round_in_progress), color = OnDark, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = onLeave) { Text(stringResource(R.string.back_to_courses), color = BrightGreen) }
        }
    }

    @Composable
    private fun HoleScreen(state: RoundViewState) {
        val hole = state.hole ?: return
        // How far the player has zoomed and moved the map. Another hole starts from the full view.
        var mapView by remember { mutableStateOf(MapView()) }
        // A measurement stays for a few seconds, then fades out and goes.
        val measureFade = remember { Animatable(1f) }
        LaunchedEffect(state.measureTarget) {
            measureFade.snapTo(1f)
            if (state.measureTarget != null) {
                delay(MEASURE_VISIBLE_MS)
                measureFade.animateTo(0f, tween(MEASURE_FADE_MS))
                viewModel.onTargetChanged(null)
            }
        }
        LaunchedEffect(state.holeRef, state.walkingToNextTee) { mapView = MapView() }
        // The simulation arrows (debug builds) show for a few seconds after the last touch.
        var padVisible by remember { mutableStateOf(false) }
        var padTouches by remember { mutableIntStateOf(0) }
        LaunchedEffect(padVisible, padTouches) {
            if (padVisible) {
                delay(PAD_HIDE_DELAY_MS)
                padVisible = false
            }
        }

        // A back swipe from the panel that saves the hole hides it, instead of leaving the round.
        BackHandler(enabled = state.phase == HolePhase.OnGreen && !state.greenPanelHidden && state.isCurrentHole, onBack = viewModel::onGreenPanelHidden)

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

            // The map is laid out in a scene 200 units wide, as tall as the screen is relative to its width. Its area
            // stops short of the chips at the top and the buttons at the bottom, so nothing important sits under them.
            val unitsPerDp = SCENE_WIDTH / maxWidth.value
            val frame = remember(maxWidth, maxHeight, statusBar, navigationBar) {
                SceneFrame(
                    width = SCENE_WIDTH,
                    height = maxHeight.value * unitsPerDp,
                    mapLeft = SIDE_MARGIN_UNITS,
                    mapTop = (statusBar.value + TOP_CONTROLS_DP) * unitsPerDp,
                    mapRight = SCENE_WIDTH - SIDE_MARGIN_UNITS,
                    mapBottom = (maxHeight.value - navigationBar.value - BOTTOM_CONTROLS_DP) * unitsPerDp,
                )
            }
            // Looking at another hole, or before the first GPS fix, the map starts at the tee.
            val player = state.position.takeIf { state.isCurrentHole } ?: hole.tee
            // The map makes room for the shots already taken, which are behind the player.
            val scene = remember(hole, player, frame, state.accuracyMeters, state.shots) {
                HoleLayout.build(hole, player, frame = frame, accuracyMeters = state.accuracyMeters?.toDouble(), alsoShow = state.shots.map { it.position })
            }
            val next = state.nextHole
            if (state.walkingToNextTee && next != null) {
                // The hole is saved, so the map shows the way to the next tee.
                val walk = remember(next, player, frame, state.accuracyMeters) {
                    WalkLayout.build(next, player, state.accuracyMeters?.toDouble(), frame = frame)
                }
                WalkMap(walk, state.imagery, Modifier.fillMaxSize())
            } else {
                val placement = scene.placement
                val aimSpot = hole.pin ?: hole.green?.let(Geo::centroid) ?: hole.line.last()
                val measure = state.measureTarget?.let { spot ->
                    MapMeasure(
                        target = placement.toScreen(spot),
                        aim = placement.toScreen(aimSpot),
                        yardsFromPlayer = Geo.distanceYards(player, spot).roundToInt(),
                        yardsToAim = Geo.distanceYards(spot, aimSpot).roundToInt(),
                    )
                }
                val shotMarkers = state.shots.map { ShotMarker(placement.toScreen(it.position), it.club) }
                HoleMap(
                    scene, state.imagery, Modifier.fillMaxSize(),
                    view = mapView, onViewChange = { mapView = it },
                    // Tapping the target again takes it away. Tapping anywhere else moves it there.
                    onTap = { point ->
                        val current = measure?.target
                        val onTarget = current != null && hypot(point.x - current.x, point.y - current.y) <= TARGET_TAP_UNITS / mapView.zoom
                        viewModel.onTargetChanged(if (onTarget) null else placement.toLatLng(point))
                    },
                    measure = measure, measureAlpha = measureFade.value, shots = shotMarkers,
                    // On another hole the map starts at the tee, so the trail stops at the last shot.
                    trailToPlayer = state.isCurrentHole,
                )
            }

            // Dim the top and bottom so the controls stay readable over bright imagery.
            Box(Modifier.fillMaxWidth().height(statusBar + 150.dp).background(Brush.verticalGradient(listOf(Color(0xD1050A06), Color.Transparent))))
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(navigationBar + 260.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6050A06)))),
            )

            // Top: the hole, the watch and GPS, and the last shot.
            Column(Modifier.padding(top = statusBar + 8.dp, start = 14.dp, end = 14.dp)) {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (state.walkingToNextTee && next != null) {
                        HoleChip(next.ref, next.effectivePar, next.lengthYards.roundToInt())
                    } else {
                        HoleChip(state.holeRef, state.par, state.lengthYards)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (state.watchEnabled) StatusChip(state.watchConnected)
                        ScorecardButton(onOpenScorecard, Modifier.padding(top = 10.dp))
                        if (state.simulating) {
                            SimulateButton(
                                onClick = { padVisible = true; padTouches++ },
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                }
                state.lastShotYards?.takeIf { state.isCurrentHole && !state.walkingToNextTee }?.let { InfoChip(stringResource(R.string.last_shot_yards, it), Modifier.padding(top = 8.dp)) }
                state.confirm?.takeIf { it.dismissed }?.let {
                    InfoChip(stringResource(R.string.confirm_shot), Modifier.padding(top = 8.dp), onClick = viewModel::onConfirmReopened)
                }
            }

            if (padVisible) {
                SimulationPad(
                    onStep = viewModel::onSimulateStep,
                    onInteract = { padTouches++ },
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                )
            }

            // Bottom: what you can do next depends on where you are in the hole.
            Column(
                Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = navigationBar + 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    !state.isCurrentHole -> {
                        InfoChip(stringResource(R.string.back_to_hole, state.currentHoleRef), onClick = viewModel::onBackToCurrentHole)
                        HoleBar(state, viewModel::onPreviousHole, viewModel::onNextHole)
                    }
                    state.phase == HolePhase.OnGreen && !state.greenPanelHidden ->
                        PuttsPanel(state, viewModel::onShotsChanged, viewModel::onPuttsChanged, viewModel::onSaveHole)
                    state.phase == HolePhase.OnGreen -> {
                        SaveScoreButton(viewModel::onGreenPanelShown)
                        HoleBar(state, viewModel::onPreviousHole, viewModel::onNextHole)
                    }
                    state.phase == HolePhase.HoleComplete -> {
                        HoleSavedPanel(state, viewModel::onStartNextHole)
                        HoleBar(state, viewModel::onPreviousHole, viewModel::onNextHole)
                    }
                    else -> {
                        ActionRow(viewModel::onAddShot, viewModel::onMarkOnGreen)
                        HoleBar(state, viewModel::onPreviousHole, viewModel::onNextHole)
                    }
                }
            }
        }

        state.confirm?.takeIf { !it.dismissed }?.let { confirm ->
            ModalBottomSheet(
                onDismissRequest = viewModel::onConfirmDismissed,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = SheetColor,
                contentColor = OnDark,
            ) {
                ConfirmSheetContent(confirm, viewModel::onClubSelected, viewModel::onShotRated, viewModel::onNotAShot)
            }
        }
    }

    private companion object {
        /** The map is laid out in a scene this many units wide, like the watch's. Labels and the GPS circle are sized to it. */
        const val SCENE_WIDTH = 200.0
        const val SIDE_MARGIN_UNITS = 22.0

        /** How long a tapped measurement stays before it fades out, and how long the fade takes. */
        const val MEASURE_VISIBLE_MS = 8_000L
        const val MEASURE_FADE_MS = 600

        /** A tap this close to the measuring target, in scene units at full zoom, is a tap on the target. */
        const val TARGET_TAP_UNITS = 10.0

        /** Room for the chips under the status bar, and for the buttons and hole bar above the bottom edge. */
        const val TOP_CONTROLS_DP = 130f
        const val BOTTOM_CONTROLS_DP = 190f
    }
}

/** Asks for location permission if the phone doesn't have it, so the map can follow the player. */
@Composable
private fun LocationPermission(onGranted: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onGranted() }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
}
