package com.justneel.golfrangefinder.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.shared.scene.WalkLayout
import com.justneel.golfrangefinder.wear.round.NextTeeState
import com.justneel.golfrangefinder.wear.round.NextTeeUI
import com.justneel.golfrangefinder.wear.round.RoundMenuActions
import com.justneel.golfrangefinder.wear.round.RoundMenuUI
import com.justneel.golfrangefinder.wear.round.SimulationActions

private fun nextTee(headingDegrees: Double?): NextTeeState {
    val finished = Fixtures.hole(1)
    val next = Fixtures.hole(2)
    // The player stands at the green of hole 1 and walks to the tee of hole 2.
    val player = finished.line.last()
    return NextTeeState(holeRef = next.ref, par = next.effectivePar, scene = WalkLayout.build(next, player, headingDegrees = headingDegrees))
}

@PreviewTest
@Preview(name = "Walk to the next tee, facing away", device = ROUND_WATCH)
@Composable
fun WalkToNextTeeTurnRight() {
    WatchPreview { NextTeeUI(nextTee(headingDegrees = 20.0), Fixtures.imagery(2), onOpenMenu = {}) }
}

@PreviewTest
@Preview(name = "Walk to the next tee, no compass", device = ROUND_WATCH)
@Composable
fun WalkToNextTeeNoCompass() {
    WatchPreview { NextTeeUI(nextTee(headingDegrees = null), Fixtures.imagery(2), onOpenMenu = {}) }
}

private val noop = {}

@PreviewTest
@Preview(name = "Menu during a hole", device = ROUND_WATCH)
@Composable
fun MenuDuringAHole() {
    WatchPreview {
        RoundMenuActions(holeComplete = false, onAddShot = noop, onOnGreen = noop, onStartNextHole = noop, onEndRound = noop)
            .let { RoundMenuUI(it, onClose = {}) }
    }
}

@PreviewTest
@Preview(name = "Menu after a hole", device = ROUND_WATCH)
@Composable
fun MenuAfterAHole() {
    WatchPreview {
        RoundMenuActions(holeComplete = true, onAddShot = noop, onOnGreen = noop, onStartNextHole = noop, onEndRound = noop)
            .let { RoundMenuUI(it, onClose = {}) }
    }
}

@PreviewTest
@Preview(name = "Menu with debug controls", device = ROUND_WATCH)
@Composable
fun MenuWithDebugControls() {
    WatchPreview {
        RoundMenuActions(
            holeComplete = false, onAddShot = noop, onOnGreen = noop, onStartNextHole = noop, onEndRound = noop,
            simulation = SimulationActions(onHit150 = noop, onHit250 = noop, onWalkToGreen = noop, onWalkToNextTee = noop),
        ).let { RoundMenuUI(it, onClose = {}) }
    }
}
