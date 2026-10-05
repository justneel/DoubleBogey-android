package com.justneel.golfrangefinder.wear.round

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.CurvedDirection
import androidx.wear.compose.foundation.CurvedLayout
import androidx.wear.compose.foundation.CurvedTextStyle
import androidx.wear.compose.foundation.basicCurvedText
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.shared.scene.HoleScene
import com.justneel.golfrangefinder.wear.R
import com.justneel.golfrangefinder.holemap.HoleMap
import com.justneel.golfrangefinder.holemap.GolfColors
import kotlin.math.roundToInt

/** How far past the edge of the fairways and the green the map is lit. The phone uses 15 m on a bigger screen. */
private const val FAIRWAY_MARGIN_METERS = 12f

/** The main screen during play: the hole map with the distance to the green. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HoleUI(
    state: RoundViewState,
    scene: HoleScene?,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxSize()
            .background(GolfColors.Rough)
            .combinedClickable(onClick = {}, onLongClick = onOpenMenu),
    ) {
        if (scene != null) {
            // Off the fairway, more of the ground around the player and toward the green is lit, easing in and out.
            val offFairwayLight by animateFloatAsState(if (scene.playerOffFairway) 1f else 0f, tween(600), label = "light")
            HoleMap(
                scene, state.imagery,
                backdrop = state.backdrop,
                shots = state.shotMarkers,
                // A straight line to the green, and a route around a dogleg. The rough beside the fairways and the green is lit too.
                straightLine = true,
                // Near the green the features' distances mean nothing, so they're left off.
                showDistances = !state.closeToGreen,
                fairwayMarginMeters = FAIRWAY_MARGIN_METERS,
                offFairwayLight = offFairwayLight,
            )
        } else {
            Text(
                stringResource(if (state.hasGpsFix) R.string.loading else R.string.waiting_for_gps),
                Modifier.align(Alignment.Center),
                textAlign = TextAlign.Center,
                color = GolfColors.Muted,
            )
        }
        // The title follows the curve of the watch's edge, at the top.
        val title = stringResource(R.string.hole_and_par, state.holeRef, state.holePar)
        CurvedLayout(Modifier.fillMaxSize()) {
            basicCurvedText(
                title,
                style = CurvedTextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6ECE6)),
            )
        }
        // After the first shot, say which shot it is and how far the last one went. This follows the bottom edge.
        if (state.shots > 0) {
            val shotText = if (state.lastShotYards != null) {
                stringResource(R.string.shot_and_last_shot, state.strokeNumber, state.lastShotYards)
            } else {
                stringResource(R.string.shot_number, state.strokeNumber)
            }
            CurvedLayout(
                Modifier.fillMaxSize(),
                anchor = 90f,
                angularDirection = CurvedDirection.Angular.CounterClockwise,
            ) {
                basicCurvedText(
                    shotText,
                    style = CurvedTextStyle(fontSize = 13.sp, color = Color(0xFFC3CEC3)),
                    angularDirection = CurvedDirection.Angular.CounterClockwise,
                )
            }
        }
    }
}
