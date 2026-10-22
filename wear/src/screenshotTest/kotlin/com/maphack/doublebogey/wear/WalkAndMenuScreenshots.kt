package com.maphack.doublebogey.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.maphack.doublebogey.shared.route.PathNetwork
import com.maphack.doublebogey.shared.scene.WalkLayout
import com.maphack.doublebogey.wear.round.NextTeeState
import com.maphack.doublebogey.wear.round.NextTeeUI
import com.maphack.doublebogey.wear.round.ActionsPageUI
import com.maphack.doublebogey.wear.round.RoundActions

private fun nextTee(headingDegrees: Double?): NextTeeState {
    val finished = Fixtures.hole(1)
    val next = Fixtures.hole(2)
    // The player stands at the green of hole 1 and walks to the tee of hole 2.
    val player = finished.line.last()
    return NextTeeState(holeRef = next.ref, par = (next.par ?: 4), scene = WalkLayout.build(next, player, headingDegrees = headingDegrees))
}

@PreviewTest
@Preview(name = "Walk to the next tee, facing away", device = ROUND_WATCH)
@Composable
fun WalkToNextTeeTurnRight() {
    WatchPreview { NextTeeUI(nextTee(headingDegrees = 20.0), Fixtures.imagery(2), backdrop = Fixtures.imagery(1)) }
}

@PreviewTest
@Preview(name = "Walk to the next tee, no compass", device = ROUND_WATCH)
@Composable
fun WalkToNextTeeNoCompass() {
    WatchPreview { NextTeeUI(nextTee(headingDegrees = null), Fixtures.imagery(2), backdrop = null) }
}

@PreviewTest
@Preview(name = "Walk to the next tee, no imagery", device = ROUND_WATCH)
@Composable
fun WalkToNextTeeNoImagery() {
    WatchPreview { NextTeeUI(nextTee(headingDegrees = null), imagery = null, backdrop = null) }
}

@PreviewTest
@Preview(name = "Walk to the next tee, along a cart path", device = ROUND_WATCH)
@Composable
fun WalkToNextTeeAlongACartPath() {
    // From the ninth green to the tenth tee, the longest walk on the course, which a cart path leads along.
    val next = Fixtures.hole(10)
    val player = Fixtures.hole(9).line.last()
    val path = PathNetwork(Fixtures.course.paths).route(player, WalkLayout.teePoint(next, player))
    val scene = WalkLayout.build(next, player, headingDegrees = null, path = path)
    WatchPreview { NextTeeUI(NextTeeState(holeRef = next.ref, par = next.par ?: 4, scene = scene), Fixtures.imagery(10), backdrop = Fixtures.imagery(9)) }
}

@PreviewTest
@Preview(name = "Walk to the next tee, along a cart path, no imagery", device = ROUND_WATCH)
@Composable
fun WalkToNextTeeAlongACartPathNoImagery() {
    val next = Fixtures.hole(10)
    val player = Fixtures.hole(9).line.last()
    val path = PathNetwork(Fixtures.course.paths).route(player, WalkLayout.teePoint(next, player))
    val scene = WalkLayout.build(next, player, headingDegrees = null, path = path)
    WatchPreview { NextTeeUI(NextTeeState(holeRef = next.ref, par = next.par ?: 4, scene = scene), imagery = null, backdrop = null) }
}

private val noop = {}

@PreviewTest
@Preview(name = "Actions page", device = ROUND_WATCH)
@Composable
fun ActionsPage() {
    WatchPreview { ActionsPageUI(RoundActions(onAddShot = noop, onAddUntrackedShot = noop, onAddPenalty = noop, onSaveScore = noop)) }
}

@PreviewTest
@Preview(name = "Actions page while walking to the tee", device = ROUND_WATCH)
@Composable
fun ActionsPageWalkingToTheTee() {
    WatchPreview { ActionsPageUI(RoundActions(onAtTee = noop, onAddShot = noop, onAddUntrackedShot = noop, onAddPenalty = noop, onSaveScore = noop)) }
}

@PreviewTest
@Preview(name = "Actions page near the green with debug controls", device = ROUND_WATCH)
@Composable
fun ActionsPageNearTheGreen() {
    WatchPreview { ActionsPageUI(RoundActions(onAddShot = noop, onAddUntrackedShot = noop, onAddPenalty = noop, onSaveScore = noop, onFinishTracking = noop, onOpenDebugLog = noop)) }
}
