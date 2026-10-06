package com.justneel.golfrangefinder.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.shared.scene.WalkLayout
import com.justneel.golfrangefinder.wear.round.NextTeeState
import com.justneel.golfrangefinder.wear.round.NextTeeUI
import com.justneel.golfrangefinder.wear.round.RoundMenuActions
import com.justneel.golfrangefinder.wear.round.RoundMenuUI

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
    WatchPreview { NextTeeUI(nextTee(headingDegrees = 20.0), Fixtures.imagery(2), backdrop = Fixtures.imagery(1), onOpenMenu = {}) }
}

@PreviewTest
@Preview(name = "Walk to the next tee, no compass", device = ROUND_WATCH)
@Composable
fun WalkToNextTeeNoCompass() {
    WatchPreview { NextTeeUI(nextTee(headingDegrees = null), Fixtures.imagery(2), backdrop = null, onOpenMenu = {}) }
}

@PreviewTest
@Preview(name = "Walk to the next tee, no imagery", device = ROUND_WATCH)
@Composable
fun WalkToNextTeeNoImagery() {
    WatchPreview { NextTeeUI(nextTee(headingDegrees = null), imagery = null, backdrop = null, onOpenMenu = {}) }
}

private val noop = {}

@PreviewTest
@Preview(name = "Menu during a hole", device = ROUND_WATCH)
@Composable
fun MenuDuringAHole() {
    WatchPreview {
        RoundMenuActions(onAddShot = noop, onOnGreen = noop, onNextHole = noop, onOpenScorecard = noop)
            .let { RoundMenuUI(it, onClose = {}) }
    }
}

@PreviewTest
@Preview(name = "Menu with debug controls", device = ROUND_WATCH)
@Composable
fun MenuWithDebugControls() {
    WatchPreview {
        RoundMenuActions(
            onAddShot = noop, onOnGreen = noop, onNextHole = noop, onOpenScorecard = noop,
        ).let { RoundMenuUI(it, onClose = {}) }
    }
}
