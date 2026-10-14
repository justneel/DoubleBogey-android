package com.justneel.golfrangefinder.phone.replay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.holemap.HoleMap
import com.justneel.golfrangefinder.holemap.ShotMarker
import com.justneel.golfrangefinder.holemap.shotDot
import com.justneel.golfrangefinder.shared.geo.Geo
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.round.BrightGreen
import com.justneel.golfrangefinder.phone.round.GlassIconButton
import com.justneel.golfrangefinder.phone.round.HoleChip
import com.justneel.golfrangefinder.phone.round.OnDark
import com.justneel.golfrangefinder.phone.round.OnDarkMuted
import com.justneel.golfrangefinder.phone.round.glass
import com.justneel.golfrangefinder.shared.scene.HoleLayout
import com.justneel.golfrangefinder.shared.scene.SceneFrame
import kotlin.math.roundToInt

/**
 * The shots of one hole of a saved round, all on the hole map at once: the club at every spot it was hit from, the
 * flight of each shot with how far it went, and where the last one ended. The arrows at the sides of the screen move
 * to the next or the previous hole, and the screen fades from one hole to the other.
 */
class RoundReplayUI(
    private val viewModel: RoundReplayViewModel,
    private val onBack: () -> Unit,
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: RoundReplayViewState) {
        Box(Modifier.fillMaxSize().background(GolfColors.Rough)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = BrightGreen)
                state.notFound -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.replay_unavailable), color = OnDark, fontSize = 16.sp)
                    TextButton(onClick = onBack) { Text(stringResource(R.string.back), color = BrightGreen) }
                }
                else -> Shots(state)
            }
        }
    }

    /** What is on the screen: a hole and its picture. When either changes, the old page fades out as the new one fades in. */
    private data class Page(val holeIndex: Int, val imagery: HoleImagery?)

    @Composable
    private fun Shots(state: RoundReplayViewState) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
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
            AnimatedContent(
                targetState = Page(state.holeIndex, state.imagery),
                transitionSpec = { fadeIn(tween(TRANSITION_MS)) togetherWith fadeOut(tween(TRANSITION_MS)) },
                label = "hole",
            ) { page -> HolePage(state, page, frame, statusBar, navigationBar) }

            GlassIconButton(onBack, stringResource(R.string.back), Modifier.align(Alignment.TopStart).padding(top = statusBar + 8.dp, start = 14.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = OnDark)
            }
            HoleArrow(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_hole), state.canGoToPrevious && !state.changingHole, viewModel::onPreviousHole,
                Modifier.align(Alignment.CenterStart).padding(start = 6.dp),
            )
            HoleArrow(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_hole), state.canGoToNext && !state.changingHole, viewModel::onNextHole,
                Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
            )
        }
    }

    /** One hole: the map with every shot, the hole's details at the top, and its result at the bottom. */
    @Composable
    private fun HolePage(state: RoundReplayViewState, page: Page, frame: SceneFrame, statusBar: Dp, navigationBar: Dp) {
        val current = state.holes.getOrNull(page.holeIndex) ?: return
        val hole = current.hole
        Box(Modifier.fillMaxSize()) {
            // The map is the hole's own way up from the tee, and fits every spot the ball visits.
            val scene = remember(current, frame) {
                HoleLayout.build(
                    hole, hole.tee, frame = frame,
                    upBearing = HoleLayout.upBearing(hole, hole.tee),
                    alsoShow = current.replay.legs.flatMap { listOf(it.from, it.to) },
                )
            }
            val placement = scene.placement
            val legs = current.replay.legs
            HoleMap(
                scene, page.imagery, Modifier.fillMaxSize(),
                shots = legs.map { leg ->
                    ShotMarker(
                        placement.toScreen(leg.from), state.club(leg.shot.clubId).shortName,
                        dot = shotDot(leg.shot.rating, state.rateHits),
                        // A putt has no distance worth showing.
                        distance = (leg.shot.distanceYards ?: Geo.distanceYards(leg.from, leg.to).roundToInt()).takeIf { it > 0 }?.let { "${it}yd" },
                    )
                },
                ball = legs.lastOrNull()?.let { placement.toScreen(it.to) },
                trailToPlayer = false,
                showPlayer = false,
                showDistances = false,
                showLineOfPlay = false,
                fairwayMarginMeters = FAIRWAY_MARGIN_METERS,
            )

            Box(Modifier.fillMaxWidth().height(statusBar + 120.dp).background(Brush.verticalGradient(listOf(Color(0xD1050A06), Color.Transparent))))
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(navigationBar + 90.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6050A06)))),
            )
            if (page.imagery != null) {
                Text(
                    stringResource(R.string.imagery_attribution),
                    Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = navigationBar + 6.dp),
                    color = Color.White.copy(alpha = 0.55f), fontSize = 8.sp,
                )
            }
            Box(Modifier.align(Alignment.TopEnd).padding(top = statusBar + 8.dp, end = 14.dp)) {
                val strokes = current.score.strokes
                HoleChip(
                    hole.ref, current.score.par ?: hole.par, hole.lengthYards.roundToInt(),
                    detail = pluralStringResource(R.plurals.round_strokes_short, strokes, strokes),
                )
            }
        }
    }

    /** An arrow at the side of the screen. It's left off the first hole's left and the last hole's right, where there's nowhere to go. */
    @Composable
    private fun HoleArrow(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
        if (!enabled) return
        GlassIconButton(onClick, description, modifier) { Icon(icon, description, tint = OnDark) }
    }

    private companion object {
        /** The same scene the round screen uses, so the map's labels and lines are the same size. */
        const val SCENE_WIDTH = 200.0
        const val SIDE_MARGIN_UNITS = 26.0
        const val FAIRWAY_MARGIN_METERS = 15f

        /** How long one hole takes to fade into the next. */
        const val TRANSITION_MS = 450

        /** Room under the status bar for the hole chip, and above the bottom edge for the imagery credit. */
        const val TOP_CONTROLS_DP = 90f
        const val BOTTOM_CONTROLS_DP = 40f
    }
}
