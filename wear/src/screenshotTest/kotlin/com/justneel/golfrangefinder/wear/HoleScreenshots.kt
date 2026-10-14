package com.justneel.golfrangefinder.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.shared.scene.HoleLayout
import com.justneel.golfrangefinder.shared.scene.SceneFrame
import com.justneel.golfrangefinder.wear.round.HoleUI
import com.justneel.golfrangefinder.wear.round.RoundViewState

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
                yardsToPin = 351, cardYards = 355,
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
@Preview(name = "Hole 3 dogleg and water", device = ROUND_WATCH)
@Composable
fun HoleWithDoglegAndWater() {
    val hole = Fixtures.hole(3)
    val scene = HoleLayout.build(hole, hole.tee)
    WatchPreview {
        HoleUI(
            state = RoundViewState(loading = false, holeRef = 3, holePar = (hole.par ?: 4), scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true),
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
    val scene = HoleLayout.build(hole, Fixtures.along(hole, 0.55), frame = SceneFrame.Watch.copy(mapBottom = 160.0))
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = 1, lastShotYards = 250, yardsToPin = 85,
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true,
            ),
            scene = scene,
        )
    }
}

@Composable
private fun Recommending(club: String, shots: Int = 1, playsLike: Int? = null, along: Double = 0.55, yardsToPin: Int = 68) {
    val hole = Fixtures.hole(3)
    val scene = HoleLayout.build(hole, Fixtures.along(hole, along), frame = SceneFrame.Watch.copy(mapBottom = 160.0))
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = shots, lastShotYards = 250.takeIf { shots > 0 }, yardsToPin = yardsToPin, recommendedClub = club, recommendedPlaysLike = playsLike,
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true,
            ),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Recommended club", device = ROUND_WATCH)
@Composable
fun RecommendedClub() = Recommending("SW")

@PreviewTest
@Preview(name = "Recommended club, plays like uphill", device = ROUND_WATCH)
@Composable
fun RecommendedClubPlaysLikeUphill() = Recommending("GW", playsLike = 75)

@PreviewTest
@Preview(name = "Recommended club, plays like downhill", device = ROUND_WATCH)
@Composable
fun RecommendedClubPlaysLikeDownhill() = Recommending("LW", playsLike = 59)

@PreviewTest
@Preview(name = "Recommended swing", device = ROUND_WATCH)
@Composable
fun RecommendedSwing() = Recommending("PW · Shortened…")

@PreviewTest
@Preview(name = "Recommended swing, small watch", device = "id:wearos_small_round")
@Composable
fun RecommendedSwingSmallWatch() = Recommending("PW · Half swi…")

@PreviewTest
@Preview(name = "Recommended club, small watch", device = "id:wearos_small_round")
@Composable
fun RecommendedClubSmallWatch() = Recommending("SW")

@PreviewTest
@Preview(name = "Recommended club, first shot", device = ROUND_WATCH)
@Composable
fun RecommendedClubFirstShot() = Recommending("6i", shots = 0, along = 0.02, yardsToPin = 152)

@PreviewTest
@Preview(name = "Hole 3 finish tracking", device = ROUND_WATCH)
@Composable
fun HoleFinishTracking() {
    val hole = Fixtures.hole(3)
    val scene = HoleLayout.build(hole, Fixtures.along(hole, 0.85), frame = SceneFrame.Watch)
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = 2, lastShotYards = 143, yardsToPin = 38,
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
    val ballSpot = Fixtures.along(hole, 0.74)
    val scene = HoleLayout.build(hole, Fixtures.along(hole, 0.8), alsoShow = listOf(ballSpot), frame = SceneFrame.Watch)
    val ball = scene.placement.toScreen(ballSpot)
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = 2, lastShotYards = 143, yardsToPin = 12,
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true, ball = ball,
            ),
            scene = scene,
        )
    }
}

@PreviewTest
@Preview(name = "Hole 8 approach over water", device = ROUND_WATCH)
@Composable
fun HoleApproachOverWater() {
    val hole = Fixtures.hole(8)
    val scene = HoleLayout.build(hole, Fixtures.along(hole, 0.72), frame = SceneFrame.Watch.copy(mapBottom = 160.0))
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 8, holePar = (hole.par ?: 4), shots = 1, lastShotYards = 180,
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
    val player = Fixtures.along(hole, 0.3)
    val scene = HoleLayout.build(hole, player)
    val spot = Fixtures.along(hole, 0.7)
    val aim = hole.pin ?: com.justneel.golfrangefinder.shared.geo.Geo.centroid(hole.green!!)
    val measure = com.justneel.golfrangefinder.holemap.MapMeasure(
        target = scene.placement.toScreen(spot), aim = scene.placement.toScreen(aim),
        yardsFromPlayer = com.justneel.golfrangefinder.shared.geo.Geo.distanceYards(player, spot).toInt(),
        yardsToAim = com.justneel.golfrangefinder.shared.geo.Geo.distanceYards(spot, aim).toInt(),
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
    val scene = HoleLayout.build(hole, Fixtures.along(hole, 0.97), frame = SceneFrame.Watch.copy(mapBottom = 160.0))
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = 2, lastShotYards = 143,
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
    val scene = HoleLayout.build(hole, Fixtures.along(hole, 0.97), frame = SceneFrame.Watch)
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = holeRef, holePar = (hole.par ?: 4), shots = 4, lastShotYards = 143, yardsToPin = 6,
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
    val scene = HoleLayout.build(hole, Fixtures.along(hole, 0.55), frame = SceneFrame.Watch.copy(mapBottom = 160.0))
    WatchPreview {
        HoleUI(
            state = RoundViewState(
                loading = false, holeRef = 3, holePar = (hole.par ?: 4), shots = 1, lastShotYards = 250, yardsToPin = 85, penaltyStrokes = 1,
                scene = scene, imagery = Fixtures.imagery(hole.ref), hasGpsFix = true,
            ),
            scene = scene,
        )
    }
}
