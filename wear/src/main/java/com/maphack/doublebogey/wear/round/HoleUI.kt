package com.maphack.doublebogey.wear.round

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberUpdatedState
import com.maphack.doublebogey.holemap.holeMapGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.maphack.doublebogey.shared.geo.DistanceUnit
import com.maphack.doublebogey.shared.scene.MapView
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.CurvedDirection
import androidx.wear.compose.foundation.CurvedLayout
import androidx.wear.compose.foundation.CurvedModifier
import androidx.wear.compose.foundation.padding
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.foundation.CurvedTextStyle
import androidx.wear.compose.foundation.basicCurvedText
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.Text
import com.maphack.doublebogey.shared.geo.LatLng
import kotlinx.coroutines.delay
import kotlin.math.hypot
import com.maphack.doublebogey.shared.scene.HoleScene
import com.maphack.doublebogey.wear.R
import com.maphack.doublebogey.wear.debug.DebugUi
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.maphack.doublebogey.holemap.HoleMap
import com.maphack.doublebogey.holemap.PlainMapStyle
import com.maphack.doublebogey.holemap.GolfColors
import kotlin.math.roundToInt

/** How far past the edge of the fairways and the green the map is lit. The phone uses 15 m on a bigger screen. */
private const val FAIRWAY_MARGIN_METERS = 12f

/** How long a tapped measurement stays before it fades out, and how long the fade takes. */
private const val MEASURE_VISIBLE_MS = 8_000L
private const val MEASURE_FADE_MS = 600

/** Screens narrower than this, in dp, are the small round watches. */
private const val SMALL_SCREEN_DP = 210

/** A recommendation longer than this, such as a club with a swing, drops "plays" from the plays-like text so it fits along the edge. */
private const val LONG_RECOMMENDATION_CHARS = 6

/** On a small screen, the recommendation is cut to this many characters, so it stays clear of the list on the left. */
private const val SMALL_SCREEN_MAX_CHARS = 9

/** The recommendation that counts the climb or drop is in the yellow of the route on the map. */
private val PLAYS_LIKE_YELLOW = Color(0xFFFFD54F)

/** How long the map keeps the player's zoom and position without a touch, and how long it takes to go back. */
private const val VIEW_RESET_MS = 10_000L
private const val VIEW_RESET_ANIMATION_MS = 400

/** A tap this close to the measuring target, in scene units, is a tap on the target. */
private const val TARGET_TAP_UNITS = 12.0

/**
 * What the hole's map needs to remember between frames: how far the player has zoomed and moved it, and how much of the
 * measurement is left. It lives above the pages, so the map under them keeps its place as the player swipes.
 */
@Stable
class HoleMapController {
    /** How far the player has zoomed and moved the map. It goes back to the usual view after a few seconds without a touch. */
    var view by mutableStateOf(MapView())

    /** Counts the pinches and drags, so the wait starts over with each one, and the animation back doesn't restart it. */
    var interactions by mutableIntStateOf(0)

    /** The measurement fades out after a few seconds, like the phone's. */
    val measureFade = Animatable(1f)
}

@Composable
fun rememberHoleMapController(state: RoundViewState, onTargetChanged: (LatLng?) -> Unit = {}): HoleMapController {
    val controller = remember { HoleMapController() }
    val currentOnTargetChanged by rememberUpdatedState(onTargetChanged)
    LaunchedEffect(state.measure != null) {
        controller.measureFade.snapTo(1f)
        if (state.measure != null) {
            delay(MEASURE_VISIBLE_MS)
            controller.measureFade.animateTo(0f, tween(MEASURE_FADE_MS))
            currentOnTargetChanged(null)
        }
    }
    LaunchedEffect(controller.interactions, state.mapAutoReturn) {
        if (controller.interactions == 0 || !state.mapAutoReturn) return@LaunchedEffect
        delay(VIEW_RESET_MS)
        val from = controller.view
        val progress = Animatable(0f)
        progress.animateTo(1f, tween(VIEW_RESET_ANIMATION_MS)) { controller.view = from.lerp(MapView(), value.toDouble()) }
    }
    LaunchedEffect(state.holeRef, state.pinchZoom, state.panMap) { controller.view = MapView() }
    DebugUi.Provide("holeMap") {
        buildJsonObject {
            put("zoom", controller.view.zoom)
            put("panX", controller.view.panX)
            put("panY", controller.view.panY)
            put("touches", controller.interactions)
            put("measureAlpha", controller.measureFade.value)
        }
    }
    return controller
}

/** The main screen during play: the hole map with the distance to the green. */
@Composable
fun HoleUI(
    state: RoundViewState,
    scene: HoleScene?,
    modifier: Modifier = Modifier,
    /** Puts the measuring target at a spot, or takes it away with null. */
    onTargetChanged: (LatLng?) -> Unit = {},
    /** Opens the screen that saves the hole. */
    onSaveHole: () -> Unit = {},
    /** Says the last shot ended where the player stands. */
    onFinishTracking: () -> Unit = {},
) {
    val controller = rememberHoleMapController(state, onTargetChanged)
    Box(modifier.fillMaxSize()) {
        HoleMapLayer(state, scene, controller)
        HoleOverlay(state, scene, controller, onTargetChanged, onSaveHole, onFinishTracking)
    }
}

/**
 * The hole's map, drawn and nothing else. The round screen keeps it under its pages, so a swipe to the holes or the
 * actions slides a dimmed page over a map that stays put.
 */
@Composable
fun HoleMapLayer(state: RoundViewState, scene: HoleScene?, controller: HoleMapController, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(GolfColors.Rough),
    ) {
        if (scene != null) {
            // Off the fairway, more of the ground around the player and toward the green is lit, easing in and out.
            val offFairwayLight by animateFloatAsState(if (scene.playerOffFairway) 1f else 0f, tween(600), label = "light")
            HoleMap(
                scene, state.imagery,
                // The touches are taken by the page on top ([HoleOverlay]), which moves [HoleMapController.view].
                view = controller.view, unit = state.unit,
                backdrop = state.backdrop,
                shots = if (state.showShotMarkers) state.shotMarkers else emptyList(),
                ball = state.ball,
                measure = state.measure,
                measureAlpha = controller.measureFade.value,
                // A straight line to the green, and a route around a dogleg. The rough beside the fairways and the green is lit too.
                straightLine = true,
                // Near the green the features' distances mean nothing, so they're left off.
                showDistances = !state.closeToGreen,
                fairwayMarginMeters = FAIRWAY_MARGIN_METERS,
                offFairwayLight = offFairwayLight,
                plainStyle = PlainMapStyle.Dark,
            )
        } else {
            Text(
                stringResource(if (state.hasGpsFix) R.string.loading else R.string.waiting_for_gps),
                Modifier.align(Alignment.Center),
                textAlign = TextAlign.Center,
                color = GolfColors.Muted,
            )
        }
    }
}

/**
 * The map page's own content, over the map: the touches that zoom, move and measure the map, the list on the left, the club
 * to use, the time, and the button at the bottom. It is transparent, and slides away with the page.
 */
@Composable
fun HoleOverlay(
    state: RoundViewState,
    scene: HoleScene?,
    controller: HoleMapController,
    onTargetChanged: (LatLng?) -> Unit = {},
    onSaveHole: () -> Unit = {},
    onFinishTracking: () -> Unit = {},
    modifier: Modifier = Modifier,
    /** False when the screen draws the time once, above its pages. */
    showTime: Boolean = true,
) {
    // The Finish tracking or Save hole button at the bottom of the map.
    val bottomButtonShowing = state.canMarkBall || state.onGreen
    val touches = if (scene == null) {
        Modifier
    } else {
        Modifier.holeMapGestures(
            scene, controller.view,
            // Pinch to zoom, and press and hold, then drag, to move the map. A quick drag still swipes between the pages.
            onViewChange = { controller.view = it; controller.interactions++ },
            panWithHoldOnly = true, allowZoom = state.pinchZoom, allowPan = state.panMap,
            // Tap a spot to see how far it is and how far from there to the green. Tap the spot again to take it away.
            // Turned on and off by the phone's Settings (WatchSettings.tapToMeasure).
            onTap = if (state.tapToMeasure) { point ->
                val current = state.measure?.target
                val onTarget = current != null && hypot(point.x - current.x, point.y - current.y) <= TARGET_TAP_UNITS
                onTargetChanged(if (onTarget) null else scene.placement.toLatLng(point))
            } else {
                null
            },
            onTargetDrag = if (state.tapToMeasure) { point -> onTargetChanged(scene.placement.toLatLng(point)) } else null,
            measure = state.measure,
        )
    }
    Box(modifier.fillMaxSize().then(touches)) {
        // Coming up to the green with a shot still being tracked, the button finishes that shot. Once it's finished, and on the
        // green, the button saves the hole. The saving screen isn't opened for the player.
        if (state.canMarkBall) {
            CompactButton(onClick = onFinishTracking, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = SAVE_HOLE_BOTTOM)) {
                Text(stringResource(R.string.action_finish_tracking))
            }
        } else if (state.onGreen) {
            CompactButton(onClick = onSaveHole, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = SAVE_HOLE_BOTTOM)) {
                Text(stringResource(R.string.save_hole))
            }
        }
        // The club the app recommends curves along the bottom edge, above the dots that show the page. A button at the bottom has that room.
        state.recommendedClub?.takeIf { !bottomButtonShowing }?.let { club ->
            // A small screen has less room along its bottom edge, and so does a long name, so they say less.
            val small = LocalConfiguration.current.screenWidthDp < SMALL_SCREEN_DP
            val short = small || club.length > LONG_RECOMMENDATION_CHARS
            val shown = if (small && club.length > SMALL_SCREEN_MAX_CHARS) club.take(SMALL_SCREEN_MAX_CHARS - 1).trimEnd() + "…" else club
            // With the climb or drop counted, the club is in white and then how far the shot plays, in the yellow of the route: "6i · plays 159".
            val playsLike = state.recommendedPlaysLike
            val playsLikeText = playsLike?.let { stringResource(if (short) R.string.plays_like_short else R.string.plays_like, state.unit.fromYards(it)) }
            val basicText = stringResource(R.string.recommended_club_short, shown)
            CurvedLayout(Modifier.fillMaxSize(), anchor = 90f, angularDirection = CurvedDirection.Angular.CounterClockwise) {
                if (playsLikeText != null) {
                    basicCurvedText(
                        "$shown · ",
                        modifier = CurvedModifier.padding(radial = PAGE_DOTS_CLEARANCE),
                        style = CurvedTextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White),
                        angularDirection = CurvedDirection.Angular.CounterClockwise,
                    )
                    basicCurvedText(
                        "\u00A0" + playsLikeText,
                        modifier = CurvedModifier.padding(radial = PAGE_DOTS_CLEARANCE),
                        style = CurvedTextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PLAYS_LIKE_YELLOW),
                        angularDirection = CurvedDirection.Angular.CounterClockwise,
                    )
                } else {
                    basicCurvedText(
                        basicText,
                        modifier = CurvedModifier.padding(radial = PAGE_DOTS_CLEARANCE),
                        style = CurvedTextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = GolfColors.Accent),
                        angularDirection = CurvedDirection.Angular.CounterClockwise,
                    )
                }
            }
        }
        // The wind: a small arrow and its speed on the right edge, over the map.
        state.windSpeed?.let { speed -> WindIndicator(speed, state.windKind, state.windTowardDegrees, Modifier.align(Alignment.CenterEnd).padding(end = WIND_EDGE_PADDING)) }
        // The time curves along the top edge. The hole, the par, and the shot are a short list on the left.
        if (showTime) TimeText()
        HoleInfoList(
            state.holeRef, state.holePar,
            yardsToPin = state.yardsToPin,
            cardYards = state.cardYardsAtTee,
            penaltyStrokes = state.penaltyStrokes,
            compact = bottomButtonShowing,
            unit = state.unit,
            strokeNumber = state.strokeNumber.takeIf { state.shots + state.untrackedShots > 0 },
            lastShotYards = state.lastShotYards.takeIf { state.shots > 0 },
            // With a button at the bottom, the list sits higher so the button has room under it.
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp, bottom = if (bottomButtonShowing) SAVE_HOLE_BUTTON_ROOM else 0.dp),
        )
    }
}

/** How far things along the bottom edge sit above it, to clear the dots that show the page. */
internal val PAGE_DOTS_CLEARANCE = 16.dp

/** How far the Finish tracking and Save hole button sits above the bottom edge: just over the dots that show the page. */
private val SAVE_HOLE_BOTTOM = 18.dp

/** The height the Finish tracking or Save hole button takes at the bottom, which the list on the left leaves free. */
private val SAVE_HOLE_BUTTON_ROOM = 56.dp
