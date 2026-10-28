package com.maphack.doublebogey.phone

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
import com.maphack.doublebogey.phone.replay.ReplayClub
import com.maphack.doublebogey.phone.replay.ReplayHole
import com.maphack.doublebogey.phone.replay.RoundReplayUI
import com.maphack.doublebogey.phone.replay.RoundReplayViewState
import com.maphack.doublebogey.phone.round.ClubOption
import com.maphack.doublebogey.phone.round.ClubRecommendationState
import com.maphack.doublebogey.phone.round.WindState
import com.maphack.doublebogey.shared.weather.WindKind
import com.maphack.doublebogey.phone.round.ConfirmState
import com.maphack.doublebogey.phone.round.ConfirmStep
import com.maphack.doublebogey.phone.round.ConfirmSheetContent
import com.maphack.doublebogey.phone.round.RoundUI
import com.maphack.doublebogey.phone.round.ShotOnMap
import com.maphack.doublebogey.phone.round.SwingOption
import com.maphack.doublebogey.phone.round.RoundViewState
import com.maphack.doublebogey.phone.round.SheetColor
import com.maphack.doublebogey.phone.round.SimulationPad
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.geo.Geo
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.round.HoleReplay
import com.maphack.doublebogey.shared.round.HoleScore
import com.maphack.doublebogey.shared.round.Shot
import com.maphack.doublebogey.shared.round.ShotRating
import kotlin.math.roundToInt

private val clubs = Fixtures.bag.clubs.map { ClubOption(it.id, it.name, it.shortName) }

/** A spot [meters] from the pin of hole [holeRef], back toward the tee. */
private fun nearPin(holeRef: Int, meters: Double): LatLng {
    val hole = Fixtures.hole(holeRef)
    val pin = hole.pin ?: hole.line.last()
    return Geo.destination(pin, Geo.bearingDegrees(pin, hole.tee), meters)
}

/** The shots of hole [holeRef] before [count], as the map marks them. */
private fun shotsOnMap(holeRef: Int, count: Int) = Fixtures.score(holeRef).shots.take(count).map {
    ShotOnMap(it.from, Fixtures.club(it.clubId)?.shortName ?: it.clubId, strokeNumber = it.strokeNumber, yards = it.distanceYards, rating = it.rating)
}

/**
 * The round screen for hole [holeRef], with the player at [at], or [fraction] of the way along it. The real round has
 * the player at the spot of [shots] + 1, so `playing(3, shots = 1)` is where the second shot of hole 3 was hit.
 */
private fun playing(holeRef: Int, fraction: Double = 0.0, shots: Int = 0, lastShotYards: Int? = null, at: LatLng? = null): RoundViewState {
    val hole = Fixtures.course.holes.first { it.ref == holeRef }
    return RoundViewState(
        loading = false, hasRound = true, hole = hole, holeRef = holeRef, par = hole.par ?: 4,
        lengthYards = hole.lengthYards.roundToInt(), currentHoleRef = holeRef,
        canGoToPreviousHole = holeRef > 1, canGoToNextHole = true,
        shotsOnHole = shots, lastShotYards = lastShotYards,
        position = at ?: hole.pointAlong(Geo.polylineLengthMeters(hole.line) * fraction), accuracyMeters = 4f,
        imagery = sampleImagery(holeRef), watchConnected = true, nextHoleRef = holeRef + 1,
    )
}

@Composable
private fun Round(state: RoundViewState) = PhonePreview { RoundUI(unused(), onLeave = {}, onFinished = {}).Content(state) }

/** Hole 3 after the drive: 223 yards down the middle, and the player is at the ball. */
private fun afterTheDrive() = playing(3, shots = 1, lastShotYards = Fixtures.score(3).shots[0].distanceYards, at = Fixtures.shotFrom(3, 2))
    .copy(shots = shotsOnMap(3, 1))

@PreviewTest
@Preview(name = "Round, on the tee", device = PHONE)
@Composable
fun RoundOnTheTee() = Round(playing(1))

@PreviewTest
@Preview(name = "Round, after a shot", device = PHONE)
@Composable
fun RoundAfterAShot() = Round(afterTheDrive())

@PreviewTest
@Preview(name = "Recommended club", device = PHONE)
@Composable
fun RecommendedClub() = Round(afterTheDrive().copy(recommendation = ClubRecommendationState("9i", 109)))

@PreviewTest
@Preview(name = "Wind in your face", device = PHONE)
@Composable
fun WindHeadwind() = Round(afterTheDrive().copy(recommendation = ClubRecommendationState("9i", 109), wind = WindState("12 mph", WindKind.Headwind, towardDegrees = 180f)))

@PreviewTest
@Preview(name = "Wind from the right, in km/h", device = PHONE)
@Composable
fun WindFromTheRight() = Round(afterTheDrive().copy(wind = WindState("19 km/h", WindKind.FromRight, towardDegrees = 250f)))

@PreviewTest
@Preview(name = "Calm", device = PHONE)
@Composable
fun WindCalm() = Round(afterTheDrive().copy(wind = WindState("1 mph", WindKind.Calm)))

@PreviewTest
@Preview(name = "Recommended club, plays like uphill", device = PHONE)
@Composable
fun RecommendedClubPlaysLikeUphill() = Round(afterTheDrive().copy(recommendation = ClubRecommendationState("8i", 109, playsLikeYards = 118)))

@PreviewTest
@Preview(name = "Recommended club, plays like downhill", device = PHONE)
@Composable
fun RecommendedClubPlaysLikeDownhill() = Round(afterTheDrive().copy(recommendation = ClubRecommendationState("PW", 109, playsLikeYards = 100)))

@PreviewTest
@Preview(name = "Recommended swing", device = PHONE)
@Composable
fun RecommendedSwing() = Round(playing(8, shots = 2, lastShotYards = 139, at = Fixtures.shotFrom(8, 3)).copy(shots = shotsOnMap(8, 2), recommendation = ClubRecommendationState("PW · Half swing", 56)))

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
    afterTheDrive()
        .copy(confirm = ConfirmState(ConfirmStep.Club, clubs, "7i", strokeNumber = 2, yardsToPin = 150)),
)

@PreviewTest
@Preview(name = "Round, on the green", device = PHONE)
@Composable
fun RoundOnTheGreen() = Round(playing(3, shots = 2, at = nearPin(3, 4.0)).copy(shots = shotsOnMap(3, 2), onGreen = true, putts = 2, greenPanelHidden = false))

@PreviewTest
@Preview(name = "Round, save panel hidden", device = PHONE)
@Composable
fun RoundSavePanelHidden() = Round(playing(3, shots = 2, at = nearPin(3, 4.0)).copy(shots = shotsOnMap(3, 2), onGreen = true, greenPanelHidden = true, canMarkBall = true))

@PreviewTest
@Preview(name = "Round, no round", device = PHONE)
@Composable
fun RoundNone() = Round(RoundViewState(loading = false, hasRound = false))

/** The map dimmed, with the sheet's contents on a sheet at the bottom. A bottom sheet is its own window, which a preview doesn't draw. */
@Composable
private fun SheetOverMap(content: @Composable () -> Unit) = PhonePreview {
    Box(Modifier.fillMaxSize()) {
        RoundUI(unused(), onLeave = {}, onFinished = {}).Content(afterTheDrive())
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

/** The clubs with a pitching wedge that has swings. */
private val clubsWithWedgeSwings = clubs.map {
    if (it.id == "pw") {
        it.copy(carryYards = 120, swings = listOf(SwingOption("half-swing", "Half swing", 80), SwingOption("shortened-half", "Shortened half swing", 60), SwingOption("mini-swing", "Mini swing", 40)))
    } else {
        it
    }
}

@PreviewTest
@Preview(name = "Shot sheet, which swing", device = PHONE)
@Composable
fun ShotSheetWhichSwing() = SheetOverMap {
    ConfirmSheetContent(
        ConfirmState(ConfirmStep.Rating, clubsWithWedgeSwings, "pw", selectedClub = clubsWithWedgeSwings.first { it.id == "pw" }, suggestedSwingId = "half-swing", strokeNumber = 2, yardsToPin = 82),
        {}, {},
    )
}

@PreviewTest
@Preview(name = "Shot sheet, which swing, rating off", device = PHONE)
@Composable
fun ShotSheetWhichSwingRatingOff() = SheetOverMap {
    ConfirmSheetContent(
        ConfirmState(
            ConfirmStep.Rating, clubsWithWedgeSwings, "pw", selectedClub = clubsWithWedgeSwings.first { it.id == "pw" },
            suggestedSwingId = "half-swing", selectedSwingId = "mini-swing", swingPicked = true, strokeNumber = 2, yardsToPin = 82, rateHits = false,
        ),
        {}, {},
    )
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
        RoundUI(unused(), onLeave = {}, onFinished = {}).Content(playing(3, at = Fixtures.shotFrom(3, 2)).copy(simulating = true))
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
    // Hole 1, a par 5: the drive, three hybrids, and the player at the fifth shot's spot, measuring toward the green.
    val hole = Fixtures.hole(1)
    val length = Geo.polylineLengthMeters(hole.line)
    Round(
        playing(1, shots = 4, lastShotYards = 178, at = Fixtures.shotFrom(1, 5)).copy(
            shots = shotsOnMap(1, 4),
            measureTarget = hole.pointAlong(length * 0.9),
        ),
    )
}

@PreviewTest
@Preview(name = "Round, dogleg", device = PHONE)
@Composable
fun RoundDogleg() {
    // Hole 8 bends toward the green. The route through the bend shows with its legs.
    val hole = Fixtures.hole(8)
    Round(playing(8).copy(position = hole.tee))
}

@PreviewTest
@Preview(name = "Round, off the fairway", device = PHONE)
@Composable
fun RoundOffTheFairway() {
    // Hole 9, third shot: 50 m off the line of play, where only the fairway and the green are lit up.
    Round(playing(9, shots = 2, lastShotYards = 162, at = Fixtures.shotFrom(9, 3)).copy(shots = shotsOnMap(9, 2)))
}

@PreviewTest
@Preview(name = "Round, fixing an earlier hole's score", device = PHONE)
@Composable
fun RoundFixingAnEarlierHole() = Round(
    // Hole 4 is being played. The player went back to hole 2, which was scored with 2 recorded shots and 3 putts.
    playing(2).copy(
        currentHoleRef = 4, isCurrentHole = false, editingPastHole = true, canGoToNextHole = true,
        shotsOnHole = 0, strokeAdjustment = 2, putts = 3, shots = emptyList(),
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
    // Hole 3 was just saved, so the round is on hole 4, and the player is still on the way to its tee, a little way from the green.
    val player = Geo.destination(next.tee, Geo.bearingDegrees(next.tee, Fixtures.hole(3).pin ?: Fixtures.hole(3).line.last()), 70.0)
    Round(
        playing(4, fraction = 0.0).copy(
            walkingToTee = true,
            imagery = sampleImagery(4), backdrop = sampleImagery(3),
            position = player,
            // The player faces about 60 degrees to the right of the way to the tee, so the map shows the tee off to the left.
            headingDegrees = Geo.bearingDegrees(player, next.tee) + 60.0,
        ),
    )
}

@PreviewTest
@Preview(name = "Round, walking to the next tee along a cart path", device = PHONE)
@Composable
fun RoundWalkingToTheNextTeeAlongACartPath() {
    // Hole 9 was just saved, so the round is on hole 10. The ninth green to the tenth tee is the longest walk, and a cart path leads along it.
    val next = Fixtures.course.holes.first { it.ref == 10 }
    val player = Fixtures.hole(9).line.last()
    val path = com.maphack.doublebogey.shared.route.PathNetwork(Fixtures.course.paths).route(player, com.maphack.doublebogey.shared.scene.WalkLayout.teePoint(next, player))
    Round(
        playing(10, fraction = 0.0).copy(
            walkingToTee = true,
            walkRoute = path,
            imagery = sampleImagery(10), backdrop = sampleImagery(9),
            position = player,
        ),
    )
}

@PreviewTest
@Preview(name = "Round, shot selected", device = PHONE)
@Composable
fun RoundShotSelected() {
    // Hole 1: the second shot, a hybrid, is selected.
    val onMap = shotsOnMap(1, 2)
    Round(playing(1, shots = 2, lastShotYards = 60, at = Fixtures.shotFrom(1, 3)).copy(shots = onMap, selectedShot = onMap[1]))
}

@PreviewTest
@Preview(name = "Round, ball is here", device = PHONE)
@Composable
fun RoundBallIsHere() {
    // Hole 1, 22 m short of the green after four shots.
    Round(playing(1, shots = 4, lastShotYards = 178, at = nearPin(1, 22.0)).copy(shots = shotsOnMap(1, 4), canMarkBall = true))
}

@PreviewTest
@Preview(name = "Round, close to the green", device = PHONE)
@Composable
fun RoundCloseToTheGreen() = Round(playing(1, shots = 4, lastShotYards = 178, at = nearPin(1, 8.0)).copy(shots = shotsOnMap(1, 4), closeToGreen = true, canMarkBall = true))

/** The shots of hole [holeRef] of the real round. Hole 9 has five shots, one of them 50 m off the line, and water. */
private fun replaying(holeRef: Int): RoundReplayViewState = RoundReplayViewState(
    loading = false,
    holes = Fixtures.round.holes.map { score ->
        val h = Fixtures.hole(score.holeRef)
        ReplayHole(h, score, HoleReplay.of(h, score))
    },
    holeIndex = Fixtures.round.holes.indexOfFirst { it.holeRef == holeRef },
    clubs = Fixtures.bag.clubs.associate { it.id to ReplayClub(it.name, it.shortName) },
    imagery = sampleImagery(holeRef),
)

@PreviewTest
@Preview(name = "Replay, hole with water", device = PHONE)
@Composable
fun ReplayHoleWithWater() = PhonePreview { RoundReplayUI(unused(), onBack = {}).Content(replaying(9)) }

@PreviewTest
@Preview(name = "Replay, first hole", device = PHONE)
@Composable
fun ReplayFirstHole() = PhonePreview { RoundReplayUI(unused(), onBack = {}).Content(replaying(1)) }

@PreviewTest
@Preview(name = "Replay, hole at par", device = PHONE)
@Composable
fun ReplayHoleAtPar() = PhonePreview { RoundReplayUI(unused(), onBack = {}).Content(replaying(3)) }

@PreviewTest
@Preview(name = "Replay, last hole", device = PHONE)
@Composable
fun ReplayLastHole() = PhonePreview { RoundReplayUI(unused(), onBack = {}).Content(replaying(18)) }

@PreviewTest
@Preview(name = "Replay, hole with no shots", device = PHONE)
@Composable
fun ReplayHoleWithNoShots() = PhonePreview { RoundReplayUI(unused(), onBack = {}).Content(replaying(17)) }
