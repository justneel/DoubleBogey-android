package com.justneel.golfrangefinder.wear.round

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.CurvedDirection
import androidx.wear.compose.foundation.CurvedLayout
import androidx.wear.compose.foundation.CurvedModifier
import androidx.wear.compose.foundation.padding
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.foundation.CurvedTextStyle
import androidx.wear.compose.foundation.basicCurvedText
import com.justneel.golfrangefinder.holemap.PlainMapStyle
import com.justneel.golfrangefinder.holemap.WalkMap
import com.justneel.golfrangefinder.holemap.rememberRouteProgress
import com.justneel.golfrangefinder.wear.R
import kotlin.math.abs
import kotlin.math.roundToInt
import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.holemap.GolfColors

/** After a hole: a map that leads the player to the next tee. */
@Composable
fun NextTeeUI(nextTee: NextTeeState, imagery: HoleImagery?, backdrop: HoleImagery?) {
    Box(
        Modifier
            .fillMaxSize()
            .background(GolfColors.Rough),
    ) {
        // The dot travels from the player to the tee, waits, and goes again.
        WalkMap(nextTee.scene, imagery, backdrop = backdrop, routeProgress = rememberRouteProgress(active = true), plainStyle = PlainMapStyle.Dark)
        // The round is already on this hole, so the title names it, and the way to its tee fills the screen.
        TimeText()
        HoleInfoList(nextTee.holeRef, nextTee.par, modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp))
        val turn = nextTee.scene.turnDegrees
        if (turn != null) {
            val advice = when {
                abs(turn) <= STRAIGHT_AHEAD_DEGREES -> stringResource(R.string.walk_straight)
                turn < 0 -> stringResource(R.string.walk_turn_left, abs(turn).roundToInt())
                else -> stringResource(R.string.walk_turn_right, turn.roundToInt())
            }
            CurvedLayout(
                Modifier.fillMaxSize(),
                anchor = 90f,
                angularDirection = CurvedDirection.Angular.CounterClockwise,
            ) {
                basicCurvedText(
                    advice,
                    modifier = CurvedModifier.padding(radial = PAGE_DOTS_CLEARANCE),
                    style = CurvedTextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = GolfColors.Accent),
                    angularDirection = CurvedDirection.Angular.CounterClockwise,
                )
            }
        }
    }
}

/** Within this many degrees of the tee's direction counts as facing it. */
private const val STRAIGHT_AHEAD_DEGREES = 15.0
