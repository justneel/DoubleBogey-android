package com.maphack.doublebogey.phone.round

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maphack.doublebogey.holemap.GolfColors
import com.maphack.doublebogey.holemap.HoleMap
import com.maphack.doublebogey.holemap.MapMeasure
import com.maphack.doublebogey.holemap.ShotMarker
import com.maphack.doublebogey.holemap.shotDot
import com.maphack.doublebogey.holemap.MapRoute
import com.maphack.doublebogey.holemap.rememberRouteProgress
import com.maphack.doublebogey.phone.R
import com.maphack.doublebogey.shared.scene.HoleLayout
import com.maphack.doublebogey.shared.geo.Geo
import com.maphack.doublebogey.shared.scene.MapView
import com.maphack.doublebogey.shared.scene.SceneFrame
import com.maphack.doublebogey.shared.scene.WalkLayout
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
        val scope = rememberCoroutineScope()
        LaunchedEffect(state.measureTarget) {
            measureFade.snapTo(1f)
            if (state.measureTarget != null) {
                delay(MEASURE_VISIBLE_MS)
                measureFade.animateTo(0f, tween(MEASURE_FADE_MS))
                viewModel.onTargetChanged(null)
            }
        }
        LaunchedEffect(state.holeRef, state.walkingToTee) { mapView = MapView() }
        val dimming by animateFloatAsState(if (state.walkingToTee) WALKING_DIMMING else 1f, tween(DIMMING_FADE_MS), label = "dimming")
        // While walking to the tee, a dot travels from the player to it, over and over.
        val routeProgress = rememberRouteProgress(state.walkingToTee)
        // The simulation arrows (debug builds) show for a few seconds after the last touch.
        var padVisible by remember { mutableStateOf(false) }
        var padTouches by remember { mutableIntStateOf(0) }
        LaunchedEffect(padVisible, padTouches) {
            if (padVisible) {
                delay(PAD_HIDE_DELAY_MS)
                padVisible = false
            }
        }

        // A back swipe while fixing an earlier hole's score goes back to the hole being played.
        BackHandler(enabled = state.editingPastHole, onBack = viewModel::onBackToCurrentHole)
        // A back swipe from the panel that saves the hole hides it, instead of leaving the round.
        BackHandler(enabled = state.onGreen && !state.greenPanelHidden && state.isCurrentHole, onBack = viewModel::onGreenPanelHidden)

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
            // After a hole is saved, this is the next hole, and the player is still on the way to its tee.
            val teeSpot = if (state.walkingToTee) WalkLayout.teePoint(hole, player) else null
            // A shot just behind the player stays on the map. One far behind is left to scroll off, so the map keeps
            // zooming in as the player walks toward the green. On the way to a tee, the map turns so the tee is up,
            // and fits the whole walk.
            // On the way to a tee, the tee is always up, and the way the player faces is the cone around their dot. Once the player
            // gets there, the map turns smoothly to the hole's direction.
            val targetUp = if (teeSpot != null) Geo.bearingDegrees(player, teeSpot) else HoleLayout.upBearing(hole, player, holdDirectionNearGreen = true)
            val turned = rememberTurnedBearing(walking = state.walkingToTee, target = targetUp)
            // The tee stays in the map's fit until the turn at the tee is over, so the map doesn't change size when the player arrives.
            val teeInView = teeSpot ?: if (turned.turning) WalkLayout.teePoint(hole, player) else null
            // The walk along the course's paths, when there is one: the points between the player and the tee.
            val walkRoute = state.walkRoute.takeIf { teeSpot != null }
            val scene = remember(hole, player, frame, state.accuracyMeters, state.shots, teeInView, turned.degrees, walkRoute) {
                HoleLayout.build(
                    hole, player, frame = frame, upBearing = turned.degrees, accuracyMeters = state.accuracyMeters?.toDouble(),
                    // Near the green, the map goes back to the hole's own direction instead of turning to face the green.
                    holdDirectionNearGreen = true,
                    alsoShow = state.shots.map { Geo.pullToward(player, it.position, SHOT_ROOM_METERS) } + listOfNotNull(teeInView) + walkRoute?.points.orEmpty(),
                )
            }
            // While walking to a tee, the map zooms in on the player and the tee. When the player gets there, it moves
            // smoothly to the hole's own view, turning at the same time.
            val pixelsPerUnit = with(LocalDensity.current) { maxWidth.toPx() } / SCENE_WIDTH
            val walkView = teeSpot?.let {
                MapView.fitting(scene.player, (walkRoute?.points ?: listOf(it)).map(scene.placement::toScreen), frame, pixelsPerUnit)
            }
            val lastWalkView = remember { arrayOf<MapView?>(null) }
            if (walkView != null) lastWalkView[0] = walkView
            val shownView = when {
                walkView != null -> walkView
                turned.turning -> (lastWalkView[0] ?: MapView()).lerp(MapView(), turned.progress)
                else -> mapView
            }
            val offFairwayLight by animateFloatAsState(if (scene.playerOffFairway) 1f else 0f, tween(LIGHT_FADE_MS), label = "light")
            run {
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
                val shotMarkers = state.shots.map { ShotMarker(placement.toScreen(it.position), it.club, selected = it == state.selectedShot, dot = shotDot(it.rating, state.rateHits)) }
                HoleMap(
                    scene, state.imagery, Modifier.fillMaxSize(),
                    view = shownView, onViewChange = { if (walkView == null && !turned.turning) mapView = it },
                    // Tapping the target again takes it away. Tapping anywhere else moves it there.
                    onTap = { point ->
                        // A tap on a shot selects it, to delete it. Anywhere else measures, and lets go of the shot.
                        val tappedShot = state.shots.filter { it.canDelete }
                            .map { it to placement.toScreen(it.position) }
                            .minByOrNull { (_, at) -> hypot(point.x - at.x, point.y - at.y) }
                            ?.takeIf { (_, at) -> hypot(point.x - at.x, point.y - at.y) <= SHOT_TAP_UNITS / shownView.zoom }
                        if (tappedShot != null) {
                            viewModel.onShotTapped(tappedShot.first)
                            return@HoleMap
                        }
                        if (state.selectedShot != null) viewModel.onShotSelectionCleared()
                        val current = measure?.target
                        val onTarget = current != null && hypot(point.x - current.x, point.y - current.y) <= TARGET_TAP_UNITS / shownView.zoom
                        val spot = placement.toLatLng(point)
                        if (!onTarget && state.measureTarget != null && !viewModel.isWorthMeasuring(spot)) {
                            // A tap outside the bounds isn't a new measurement, and it lets go of the old one: it fades out.
                            scope.launch {
                                measureFade.animateTo(0f, tween(MEASURE_FADE_MS))
                                viewModel.onTargetChanged(null)
                            }
                            return@HoleMap
                        }
                        viewModel.onTargetChanged(if (onTarget) null else spot)
                    },
                    // Dragging the target moves it, and the distances follow the finger. A spot the view model won't measure to leaves the target where it was.
                    onTargetDrag = { point -> viewModel.onTargetChanged(placement.toLatLng(point)) },
                    measure = measure, measureAlpha = measureFade.value, shots = shotMarkers, unit = state.unit,
                    ball = state.ballAt?.let { placement.toScreen(it) },
                    backdrop = state.backdrop,
                    route = teeSpot?.let {
                        MapRoute(
                            to = placement.toScreen(it),
                            via = walkRoute?.points.orEmpty().drop(1).dropLast(1).map(placement::toScreen),
                        )
                    },
                    routeProgress = routeProgress,
                    // The distances to the hole's features mean nothing from far away, so they wait until the player is on the hole.
                    // The distances to the hole's features mean nothing from far away, and they wait out the turn at the tee.
                    showDistances = !state.walkingToTee && !turned.turning && !state.closeToGreen,
                    // A straight line to the green, and a route around a dogleg. While walking to the tee, the route to the tee replaces them.
                    straightLine = !state.walkingToTee && !turned.turning,
                    // The walk to a tee may not be a straight line, so the ground around it isn't dimmed. The dimming comes
                    // back gradually once the player is at the tee.
                    dimming = dimming,
                    // Off the fairway, more of the ground around the player and toward the green is lit, easing in and out as the player crosses the edge.
                    offFairwayLight = offFairwayLight,
                    // The rough beside the fairways and the green is lit too, so the hole isn't a bright strip in the dark.
                    fairwayMarginMeters = FAIRWAY_MARGIN_METERS,
                    // While the map guides them to the tee, the way the player faces is a cone from their dot, relative to the tee at the top.
                    showAccuracy = !state.walkingToTee,
                    playerFacingDegrees = if (state.walkingToTee) state.headingDegrees?.let { Geo.angleDeltaDegrees(targetUp, it).toFloat() } else null,
                )
            }

            // Dim the top and bottom so the controls stay readable over bright imagery.
            Box(Modifier.fillMaxWidth().height(statusBar + 150.dp).background(Brush.verticalGradient(listOf(Color(0xD1050A06), Color.Transparent))))
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(navigationBar + 260.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6050A06)))),
            )

            // Esri asks for its credit wherever its imagery is drawn.
            if (state.imagery != null || state.backdrop != null) {
                Text(
                    stringResource(R.string.imagery_attribution),
                    Modifier.align(Alignment.BottomCenter).padding(bottom = navigationBar + 2.dp),
                    color = Color.White.copy(alpha = 0.55f), fontSize = 8.sp,
                )
            }

            // Top: the hole, the watch and GPS, and the last shot.
            Column(Modifier.padding(top = statusBar + 8.dp, start = 14.dp, end = 14.dp)) {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HoleChip(state.holeRef, state.par, state.lengthYards, unit = state.unit)
                    Column(horizontalAlignment = Alignment.End) {
                        if (state.watchEnabled) StatusChip(state.watchConnected)
                        ScorecardButton(onOpenScorecard, Modifier.padding(top = 10.dp))
                        state.wind?.takeIf { state.isCurrentHole && !state.walkingToTee }?.let { WindIndicator(it, Modifier.padding(top = 10.dp)) }
                        if (state.simulating) {
                            SimulateButton(
                                onClick = { padVisible = true; padTouches++ },
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                }
                state.lastShotYards?.takeIf { state.isCurrentHole }?.let { InfoChip(stringResource(R.string.last_shot_yards, state.unit.format(it)), Modifier.padding(top = 8.dp)) }
                state.recommendation?.takeIf { state.isCurrentHole }?.let { RecommendationChip(it, Modifier.padding(top = 8.dp), state.unit) }
                // Penalty strokes added on the hole, so the player sees they're counted.
                if (state.isCurrentHole && state.penaltyStrokes > 0) InfoChip(stringResource(R.string.penalty_on_map, state.penaltyStrokes), Modifier.padding(top = 8.dp))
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
                if (state.isCurrentHole) {
                    state.selectedShot?.let { shot ->
                        SelectedShotCard(shot, onDelete = viewModel::onDeleteSelectedShot, onClose = viewModel::onShotSelectionCleared, unit = state.unit)
                    }
                    // On the green it's beside Save hole. Short of it, it sits above the buttons for the hole.
                    if (state.canMarkBall && !state.onGreen) FinishTrackingButton(viewModel::onBallHere)
                }
                when {
                    !state.isCurrentHole -> {
                        InfoChip(stringResource(R.string.back_to_hole, state.currentHoleRef), onClick = viewModel::onBackToCurrentHole)
                        // An earlier hole: its score is here to fix, or to fill in if the hole was skipped.
                        if (state.editingPastHole) PuttsPanel(state, viewModel::onShotsChanged, viewModel::onPuttsChanged, viewModel::onSaveHole, onPenaltiesChanged = viewModel::onPenaltiesChanged)
                        HoleBar(state, viewModel::onPreviousHole, viewModel::onNextHole)
                    }
                    state.onGreen && !state.greenPanelHidden ->
                        PuttsPanel(state, viewModel::onShotsChanged, viewModel::onPuttsChanged, viewModel::onSaveHole, onPenaltiesChanged = viewModel::onPenaltiesChanged)
                    state.onGreen -> {
                        GreenActions(state.canMarkBall, onFinishTracking = viewModel::onBallHere, onSaveHole = viewModel::onGreenPanelShown)
                        HoleBar(state, viewModel::onPreviousHole, viewModel::onNextHole)
                    }
                    else -> {
                        ActionRow(viewModel::onAddShot, viewModel::onMarkOnGreen)
                        HoleBar(state, viewModel::onPreviousHole, viewModel::onNextHole)
                    }
                }
            }
        }

        state.confirm?.let { confirm ->
            ModalBottomSheet(
                onDismissRequest = viewModel::onConfirmDismissed,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = SheetColor,
                contentColor = OnDark,
            ) {
                ConfirmSheetContent(confirm, viewModel::onClubSelected, viewModel::onShotRated, onSave = viewModel::onSaveShot, onCancel = viewModel::onConfirmDismissed, onSwingSelected = viewModel::onSwingSelected)
            }
        }
    }

    private companion object {
        /** The map is laid out in a scene this many units wide, like the watch's. Labels and the GPS circle are sized to it. */
        const val SCENE_WIDTH = 200.0
        const val SIDE_MARGIN_UNITS = 22.0

        /** How dim the map is while the player walks to a tee: almost not at all. */
        const val WALKING_DIMMING = 0.1f

        /** How far past the edge of the fairways and the green the map is lit. */
        const val FAIRWAY_MARGIN_METERS = 15f

        /** How long the extra light for a player off the fairway takes to fade in or out. */
        const val LIGHT_FADE_MS = 600

        /** How long the dimming takes to come back once the player is at the tee. */
        const val DIMMING_FADE_MS = 900

        /** The map makes room for a shot this far behind the player, and no farther. */
        const val SHOT_ROOM_METERS = 25.0

        /** How long a tapped measurement stays before it fades out, and how long the fade takes. */
        const val MEASURE_VISIBLE_MS = 8_000L
        const val MEASURE_FADE_MS = 600

        /** A tap this close to the measuring target, in scene units at full zoom, is a tap on the target. */
        const val TARGET_TAP_UNITS = 10.0

        /** A tap this close to a shot, in scene units at full zoom, selects it. */
        const val SHOT_TAP_UNITS = 12.0

        /** Room for the chips under the status bar, and for the buttons and hole bar above the bottom edge. */
        const val TOP_CONTROLS_DP = 130f
        const val BOTTOM_CONTROLS_DP = 190f
    }
}

/** The direction that is up on the map, in compass degrees, and whether it's in the middle of turning. */
private class TurnedBearing(val degrees: Double, val turning: Boolean, val progress: Double)

/** What [rememberTurnedBearing] keeps between frames. It isn't snapshot state, because it's only read while composing. */
private class TurnTracker(var wasWalking: Boolean, var lastShown: Double) {
    var from = 0.0
    var startNanos = 0L
    var turning = false
    var generation = 0
}

/**
 * The direction that is up on the map. It's [target] all the time, except when a walk to a tee ends: then it turns
 * smoothly, over [TURN_MS], from the direction the map had during the walk to the new [target], taking the short way
 * round. The map faces the tee for the whole walk, so the player always knows which way to go, and turns once they're there.
 */
@Composable
private fun rememberTurnedBearing(walking: Boolean, target: Double): TurnedBearing {
    val tracker = remember { TurnTracker(wasWalking = walking, lastShown = target) }
    // The turn starts in the same pass that sees the walk end, so the first frame after it is still the old direction.
    if (tracker.wasWalking && !walking) {
        tracker.from = tracker.lastShown
        tracker.startNanos = System.nanoTime()
        tracker.turning = true
        tracker.generation++
    }
    tracker.wasWalking = walking
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(tracker.generation) {
        if (!tracker.turning) return@LaunchedEffect
        while (System.nanoTime() - tracker.startNanos < TURN_MS * 1_000_000L) {
            // Reading each frame's time asks for a new composition, which is what moves the map.
            frame = withFrameNanos { it }
        }
        tracker.turning = false
        frame = withFrameNanos { it }
    }
    // Reads the frame so the map is composed again for each one while turning.
    @Suppress("UNUSED_VARIABLE") val tick = frame
    val progress = if (tracker.turning) {
        FastOutSlowInEasing.transform(((System.nanoTime() - tracker.startNanos) / (TURN_MS * 1_000_000.0)).coerceIn(0.0, 1.0).toFloat()).toDouble()
    } else {
        1.0
    }
    val shown = if (tracker.turning) tracker.from + Geo.angleDeltaDegrees(tracker.from, target) * progress else target
    tracker.lastShown = shown
    return TurnedBearing(shown, tracker.turning, progress)
}

/** How long the map takes to turn to the hole's direction once the player is at the tee. */
private const val TURN_MS = 900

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
