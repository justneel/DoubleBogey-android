package com.maphack.doublebogey.wear

import com.maphack.doublebogey.shared.weather.WindKind
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.scene.HoleLayout
import com.maphack.doublebogey.shared.scene.SceneFrame
import com.maphack.doublebogey.wear.round.HoleUI
import com.maphack.doublebogey.wear.round.RoundViewState

@PreviewTest
@Preview(name = "Hole 1 on the tee", device = ROUND_WATCH)
@Composable
fun HoleOnTheTee() {
    val hole = Fixtures.hole(1)
    val scene = HoleLayout.build(hole, hole.tee)
    WatchPreview {
        HoleUI(
            state = RoundViewState(loading = false, holeRef = 1, holePar = (hole.par ?: 4), scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Hole 1 on the tee, with the scorecard's yardage", device = ROUND_WATCH)
@Composable
fun HoleOnTheTeeWithScorecardYards() {
    val hole = Fixtures.hole(1)
    val scene = HoleLayout.build(hole, hole.tee)
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 1, holePar = (hole.par ?: 4), scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true,
                yardsToPin = Fixtures.yardsToPin(hole, hole.tee), cardYards = 464,
            ),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Hole 1, par unknown", device = ROUND_WATCH)
@Composable
fun HoleWithoutPar() {
    val hole = Fixtures.hole(1)
    val scene = HoleLayout.build(hole, hole.tee)
    WatchPreview {
        HoleUI(
            state = RoundViewState(loading = false, holeRef = 1, holePar = null, scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Hole 1 without imagery", device = ROUND_WATCH)
@Composable
fun HoleWithoutImagery() {
    val hole = Fixtures.hole(1)
    val scene = HoleLayout.build(hole, hole.tee)
    WatchPreview {
        HoleUI(
            state = RoundViewState(loading = false, holeRef = 1, holePar = (hole.par ?: 4), scene = scene, hasGpsFix = true),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Hole 9 dogleg and water", device = ROUND_WATCH)
@Composable
fun HoleWithDoglegAndWater() {
    val hole = Fixtures.hole(9)
    val scene = HoleLayout.build(hole, hole.tee)
    WatchPreview {
        HoleUI(
            state = RoundViewState(loading = false, holeRef = 9, holePar = (hole.par ?: 4), scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Hole 3 after the first shot", device = ROUND_WATCH)
@Composable
fun HoleAfterTheFirstShot() {
    val hole = Fixtures.hole(3)
    // After a shot, a line of text curves along the bottom edge, so the map ends higher.
    val player = Fixtures.shotFrom(3, 2)
    val scene = HoleLayout.build(hole, player, frame = SceneFrame.Watch.copy(mapBottom = 160.0))
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = 1, lastShotYards = 223, yardsToPin = Fixtures.yardsToPin(hole, player),
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true,
            ),
            scene = scene,
        )
    }
}

@Composable
private fun Recommending(club: String, shots: Int = 1, playsLike: Int? = null, holeRef: Int = 3, player: LatLng? = null, windSpeed: String? = null, windKind: WindKind? = null, windToward: Float = 0f) {
    val hole = Fixtures.hole(holeRef)
    val at = player ?: if (shots > 0) Fixtures.shotFrom(holeRef, 2) else hole.tee
    val scene = HoleLayout.build(hole, at, frame = SceneFrame.Watch.copy(mapBottom = 160.0))
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = holeRef, holePar = (hole.par ?: 4), shots = shots, lastShotYards = 223.takeIf { shots > 0 }, yardsToPin = Fixtures.yardsToPin(hole, at), recommendedClub = club, recommendedPlaysLike = playsLike, windSpeed = windSpeed, windKind = windKind, windTowardDegrees = windToward,
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true,
            ),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Recommended club", device = ROUND_WATCH)
@Composable
fun RecommendedClub() = Recommending("PW")

@PreviewTest
@Preview(name = "Recommended club, plays like uphill", device = ROUND_WATCH)
@Composable
fun RecommendedClubPlaysLikeUphill() = Recommending("9i", playsLike = 118)

@PreviewTest
@Preview(name = "Recommended club, plays like downhill", device = ROUND_WATCH)
@Composable
fun RecommendedClubPlaysLikeDownhill() = Recommending("SW", playsLike = 100)

@PreviewTest
@Preview(name = "Wind in your face", device = ROUND_WATCH)
@Composable
fun WindHeadwind() = Recommending("PW", windSpeed = "12 mph", windKind = WindKind.Headwind, windToward = 180f)

@PreviewTest
@Preview(name = "Wind from the right, small watch", device = "id:wearos_small_round")
@Composable
fun WindFromTheRightSmallWatch() = Recommending("PW", windSpeed = "19 km/h", windKind = WindKind.FromRight, windToward = 250f)

@PreviewTest
@Preview(name = "Recommended swing", device = ROUND_WATCH)
@Composable
fun RecommendedSwing() = Recommending("PW · Shortened…", holeRef = 8, player = Fixtures.shotFrom(8, 3))

@PreviewTest
@Preview(name = "Recommended swing, small watch", device = "id:wearos_small_round")
@Composable
fun RecommendedSwingSmallWatch() = Recommending("PW · Half swi…", holeRef = 8, player = Fixtures.shotFrom(8, 3))

@PreviewTest
@Preview(name = "Recommended club, small watch", device = "id:wearos_small_round")
@Composable
fun RecommendedClubSmallWatch() = Recommending("PW")

@PreviewTest
@Preview(name = "Recommended club, first shot", device = ROUND_WATCH)
@Composable
fun RecommendedClubFirstShot() = Recommending("7i", shots = 0, holeRef = 2)

@PreviewTest
@Preview(name = "Hole 3 finish tracking", device = ROUND_WATCH)
@Composable
fun HoleFinishTracking() {
    val hole = Fixtures.hole(3)
    val player = Fixtures.nearPin(hole, 27.0)
    val scene = HoleLayout.build(hole, player, frame = SceneFrame.Watch)
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = 2, lastShotYards = 109, yardsToPin = Fixtures.yardsToPin(hole, player),
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true, canMarkBall = true,
            ),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Hole 3 last shot marked", device = ROUND_WATCH)
@Composable
fun HoleLastShotMarked() {
    val hole = Fixtures.hole(3)
    // The player said the last shot ended a little way back, before the putts, and the map keeps it in view.
    val ballSpot = Fixtures.nearPin(hole, 14.0)
    val scene = HoleLayout.build(hole, Fixtures.nearPin(hole, 9.0), alsoShow = listOf(ballSpot), frame = SceneFrame.Watch)
    val ball = scene.placement.toScreen(ballSpot)
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = 2, lastShotYards = 109, yardsToPin = 10,
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true, ball = ball,
            ),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Hole 10 approach over water", device = ROUND_WATCH)
@Composable
fun HoleApproachOverWater() {
    val hole = Fixtures.hole(10)
    val scene = HoleLayout.build(hole, Fixtures.shotFrom(10, 3), frame = SceneFrame.Watch.copy(mapBottom = 160.0))
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 10, holePar = (hole.par ?: 4), shots = 2, lastShotYards = Fixtures.score(10).shots[1].distanceYards,
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true,
            ),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Waiting for GPS", device = ROUND_WATCH)
@Composable
fun HoleWaitingForGps() {
    WatchPreview {
        HoleUI(state = RoundViewState(loading = false, holeRef = 1, holePar = 4, hasGpsFix = false), scene = null)
    }
}

@PreviewTest
@Preview(name = "Hole 3 measuring a spot", device = ROUND_WATCH)
@Composable
fun HoleMeasuringASpot() {
    val hole = Fixtures.hole(3)
    val player = Fixtures.shotFrom(3, 2)
    val scene = HoleLayout.build(hole, player)
    val spot = Fixtures.along(hole, 0.85)
    val aim = hole.pin ?: com.maphack.doublebogey.shared.geo.Geo.centroid(hole.green!!)
    val measure = com.maphack.doublebogey.holemap.MapMeasure(
        target = scene.placement.toScreen(spot), aim = scene.placement.toScreen(aim),
        yardsFromPlayer = com.maphack.doublebogey.shared.geo.Geo.distanceYards(player, spot).toInt(),
        yardsToAim = com.maphack.doublebogey.shared.geo.Geo.distanceYards(spot, aim).toInt(),
    )
    WatchPreview {
        HoleUI(
            state = RoundViewState(loading = false, holeRef = 3, holePar = (hole.par ?: 4), scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true, measure = measure),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Hole 3 on the green", device = ROUND_WATCH)
@Composable
fun HoleOnTheGreen() {
    val hole = Fixtures.hole(3)
    val scene = HoleLayout.build(hole, Fixtures.nearPin(hole, 4.0), frame = SceneFrame.Watch.copy(mapBottom = 160.0))
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = 2, lastShotYards = 109,
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true, onGreen = true, closeToGreen = true,
            ),
            scene = scene,
        )
    }
}

/** The hole after several shots, with the player on the green: the info list on the left is at its tallest, and Save hole shows. */
@Composable
private fun OnTheGreenAfterSeveralShots(holeRef: Int) {
    val hole = Fixtures.hole(3)
    val scene = HoleLayout.build(hole, Fixtures.nearPin(hole, 5.0), frame = SceneFrame.Watch)
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = holeRef, holePar = (hole.par ?: 4), shots = 4, lastShotYards = 109, yardsToPin = 6,
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true, onGreen = true, closeToGreen = true,
            ),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Hole 3 on the green after four shots", device = ROUND_WATCH)
@Composable
fun HoleOnTheGreenAfterFourShots() = OnTheGreenAfterSeveralShots(3)

@PreviewTest
@Preview(name = "Hole 18 on the green after four shots, small watch", device = "id:wearos_small_round")
@Composable
fun HoleOnTheGreenAfterFourShotsSmallWatch() = OnTheGreenAfterSeveralShots(18)

@PreviewTest
@Preview(name = "Hole 3 after the first shot, with a penalty", device = ROUND_WATCH)
@Composable
fun HoleAfterTheFirstShotWithAPenalty() {
    val hole = Fixtures.hole(3)
    val player = Fixtures.shotFrom(3, 2)
    val scene = HoleLayout.build(hole, player, frame = SceneFrame.Watch.copy(mapBottom = 160.0))
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = 1, lastShotYards = 223, yardsToPin = Fixtures.yardsToPin(hole, player), penaltyStrokes = 1,
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true,
            ),
            scene = scene,
        )
    }
}
