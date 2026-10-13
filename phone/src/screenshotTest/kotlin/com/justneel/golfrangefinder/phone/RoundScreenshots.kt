package com.justneel.golfrangefinder.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.phone.round.ClubOption
import com.justneel.golfrangefinder.phone.round.ConfirmState
import com.justneel.golfrangefinder.phone.round.ConfirmStep
import com.justneel.golfrangefinder.phone.round.ConfirmSheetContent
import com.justneel.golfrangefinder.phone.round.RoundUI
import com.justneel.golfrangefinder.phone.round.ShotOnMap
import com.justneel.golfrangefinder.phone.round.RoundViewState
import com.justneel.golfrangefinder.phone.round.SheetColor
import com.justneel.golfrangefinder.phone.round.SimulationPad
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.geo.Geo
import kotlin.math.roundToInt

private val clubs = ClubBag.Default.clubs.map { ClubOption(it.id, it.name, it.shortName) }

/** The round screen for hole [holeRef], with the player [fraction] of the way along it. */
private fun playing(holeRef: Int, fraction: Double = 0.0, shots: Int = 0, lastShotYards: Int? = null): RoundViewState {
    val hole = Fixtures.course.holes.first { it.ref == holeRef }
    return RoundViewState(
        loading = false, hasRound = true, hole = hole, holeRef = holeRef, par = hole.par ?: 4,
        lengthYards = hole.lengthYards.roundToInt(), currentHoleRef = holeRef,
        canGoToPreviousHole = holeRef > 1, canGoToNextHole = true,
        shotsOnHole = shots, lastShotYards = lastShotYards,
        position = hole.pointAlong(Geo.polylineLengthMeters(hole.line) * fraction), accuracyMeters = 4f,
        imagery = sampleImagery(holeRef), watchConnected = true, nextHoleRef = holeRef + 1,
    )
}

@Composable
private fun Round(state: RoundViewState) = PhonePreview { RoundUI(unused(), onLeave = {}, onFinished = {}).Content(state) }

@PreviewTest
@Preview(name = "Round, on the tee", device = PHONE)
@Composable
fun RoundOnTheTee() = Round(playing(1))

@PreviewTest
@Preview(name = "Round, after a shot", device = PHONE)
@Composable
fun RoundAfterAShot() = Round(playing(3, fraction = 0.4, shots = 1, lastShotYards = 152))

@PreviewTest
@Preview(name = "Round, waiting for GPS", device = PHONE)
@Composable
fun RoundWaitingForGps() = Round(playing(8).copy(position = null, accuracyMeters = null, watchConnected = false))

@PreviewTest
@Preview(name = "Round, looking at another hole", device = PHONE)
@Composable
fun RoundLookingAtAnotherHole() = Round(playing(4).copy(currentHoleRef = 3, isCurrentHole = false, position = null))

@PreviewTest
@Preview(name = "Round, swing set aside", device = PHONE)
@Composable
fun RoundSwingSetAside() = Round(
    playing(3, fraction = 0.4, shots = 1)
        .copy(confirm = ConfirmState(ConfirmStep.Club, clubs, "7i", strokeNumber = 2, yardsToPin = 150)),
)

@PreviewTest
@Preview(name = "Round, on the green", device = PHONE)
@Composable
fun RoundOnTheGreen() = Round(playing(3, fraction = 0.97, shots = 2).copy(onGreen = true, putts = 2, greenPanelHidden = false))

@PreviewTest
@Preview(name = "Round, save panel hidden", device = PHONE)
@Composable
fun RoundSavePanelHidden() = Round(playing(3, fraction = 0.97, shots = 2).copy(onGreen = true, greenPanelHidden = true, canMarkBall = true))

@PreviewTest
@Preview(name = "Round, no round", device = PHONE)
@Composable
fun RoundNone() = Round(RoundViewState(loading = false, hasRound = false))

/** The map dimmed, with the sheet's contents on a sheet at the bottom. A bottom sheet is its own window, which a preview doesn't draw. */
@Composable
private fun SheetOverMap(content: @Composable () -> Unit) = PhonePreview {
    Box(Modifier.fillMaxSize()) {
        RoundUI(unused(), onLeave = {}, onFinished = {}).Content(playing(3, fraction = 0.4, shots = 1))
        Box(Modifier.fillMaxSize().background(Color(0x8C040805)))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(SheetColor, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).padding(top = 12.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(5.dp).background(Color(0x40FFFFFF), RoundedCornerShape(3.dp)))
            Box(Modifier.height(14.dp))
            content()
        }
    }
}

@PreviewTest
@Preview(name = "Shot sheet, choose a club", device = PHONE)
@Composable
fun ShotSheetChooseAClub() = SheetOverMap {
    ConfirmSheetContent(ConfirmState(ConfirmStep.Club, clubs, "7i", strokeNumber = 2, yardsToPin = 152), {}, {})
}

@PreviewTest
@Preview(name = "Shot sheet, rating off", device = PHONE)
@Composable
fun ShotSheetRatingOff() = SheetOverMap {
    ConfirmSheetContent(ConfirmState(ConfirmStep.Club, clubs, "7i", strokeNumber = 2, yardsToPin = 152, rateHits = false), {}, {})
}

@PreviewTest
@Preview(name = "Shot sheet, rate the hit", device = PHONE)
@Composable
fun ShotSheetRateTheHit() = SheetOverMap {
    ConfirmSheetContent(
        ConfirmState(ConfirmStep.Rating, clubs, "7i", selectedClub = clubs.first { it.id == "7i" }, strokeNumber = 2, yardsToPin = 152),
        {}, {},
    )
}

@PreviewTest
@Preview(name = "Round, simulation arrows", device = PHONE)
@Composable
fun RoundSimulationArrows() = PhonePreview {
    Box(Modifier.fillMaxSize()) {
        RoundUI(unused(), onLeave = {}, onFinished = {}).Content(playing(3, fraction = 0.4).copy(simulating = true))
        SimulationPad(
            onStep = { _, _ -> }, onInteract = {},
            Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
        )
    }
}

@PreviewTest
@Preview(name = "Round, measuring and shots taken", device = PHONE)
@Composable
fun RoundMeasuringAndShots() {
    val hole = Fixtures.course.holes.first { it.ref == 1 }
    val length = Geo.polylineLengthMeters(hole.line)
    Round(
        playing(1, fraction = 0.55, shots = 2).copy(
            shots = listOf(ShotOnMap(hole.pointAlong(0.0), "Dr"), ShotOnMap(hole.pointAlong(length * 0.3), "5i")),
            measureTarget = hole.pointAlong(length * 0.8),
        ),
    )
}

@PreviewTest
@Preview(name = "Round, dogleg", device = PHONE)
@Composable
fun RoundDogleg() {
    // Buchanan Fields has no dogleg, so this hole's line is bent halfway to the green to show the route around it.
    val hole = Fixtures.course.holes.first { it.ref == 8 }
    val green = hole.line.last()
    val halfway = hole.pointAlong(Geo.polylineLengthMeters(hole.line) / 2)
    val bend = Geo.destination(halfway, Geo.bearingDegrees(hole.tee, green) + 90.0, 55.0)
    val bent = hole.copy(line = listOf(hole.tee, bend, green))
    Round(playing(8).copy(hole = bent, position = hole.tee, lengthYards = bent.lengthYards.roundToInt()))
}

@PreviewTest
@Preview(name = "Round, off the fairway", device = PHONE)
@Composable
fun RoundOffTheFairway() {
    // In the rough beside the fairway, where only the fairway and the green are lit up.
    val hole = Fixtures.course.holes.first { it.ref == 7 }
    val onLine = hole.pointAlong(Geo.polylineLengthMeters(hole.line) * 0.55)
    val inRough = Geo.destination(onLine, Geo.bearingDegrees(hole.tee, hole.line.last()) + 90.0, 40.0)
    Round(playing(7).copy(position = inRough))
}

@PreviewTest
@Preview(name = "Round, fixing an earlier hole's score", device = PHONE)
@Composable
fun RoundFixingAnEarlierHole() = Round(
    // Hole 4 is being played. The player went back to hole 2, which was scored with 3 shots and 2 putts.
    playing(2).copy(
        currentHoleRef = 4, isCurrentHole = false, editingPastHole = true, canGoToNextHole = true,
        shotsOnHole = 0, strokeAdjustment = 3, putts = 2, shots = emptyList(),
    ),
)

@PreviewTest
@Preview(name = "Round, debug button", device = PHONE)
@Composable
fun RoundDebugButton() = Round(playing(1).copy(simulating = true))

@PreviewTest
@Preview(name = "Round, walking to the next tee", device = PHONE)
@Composable
fun RoundWalkingToTheNextTee() {
    val next = Fixtures.course.holes.first { it.ref == 4 }
    // Hole 3 was just saved, so the round is on hole 4, and the player is still on the way to its tee.
    Round(
        playing(4, fraction = 0.0).copy(
            walkingToTee = true,
            imagery = sampleImagery(4), backdrop = sampleImagery(3),
            position = Geo.destination(next.tee, 200.0, 70.0),
            // The player faces about 60 degrees to the right of the way to the tee, so the map shows the tee off to the left.
            headingDegrees = Geo.bearingDegrees(Geo.destination(next.tee, 200.0, 70.0), next.tee) + 60.0,
        ),
    )
}

@PreviewTest
@Preview(name = "Round, shot selected", device = PHONE)
@Composable
fun RoundShotSelected() {
    val hole = Fixtures.course.holes.first { it.ref == 1 }
    val length = Geo.polylineLengthMeters(hole.line)
    val driver = ShotOnMap(hole.pointAlong(0.0), "Dr", strokeNumber = 1, yards = 238)
    val fiveIron = ShotOnMap(hole.pointAlong(length * 0.3), "5i", strokeNumber = 2)
    Round(playing(1, fraction = 0.55, shots = 2).copy(shots = listOf(driver, fiveIron), selectedShot = fiveIron))
}

@PreviewTest
@Preview(name = "Round, ball is here", device = PHONE)
@Composable
fun RoundBallIsHere() {
    val hole = Fixtures.course.holes.first { it.ref == 1 }
    Round(playing(1, fraction = 0.92, shots = 2).copy(canMarkBall = true, position = Geo.destination(hole.line.last(), Geo.bearingDegrees(hole.line.last(), hole.tee), 22.0)))
}

@PreviewTest
@Preview(name = "Round, close to the green", device = PHONE)
@Composable
fun RoundCloseToTheGreen() = Round(playing(1, fraction = 0.985, shots = 2).copy(closeToGreen = true, canMarkBall = true))
