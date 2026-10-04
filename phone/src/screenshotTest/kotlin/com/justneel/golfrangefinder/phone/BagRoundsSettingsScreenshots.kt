package com.justneel.golfrangefinder.phone

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.phone.bag.BagItem
import com.justneel.golfrangefinder.phone.bag.BagUI
import com.justneel.golfrangefinder.phone.bag.BagViewState
import com.justneel.golfrangefinder.phone.rounddetail.HoleResultRow
import com.justneel.golfrangefinder.phone.rounddetail.RoundDetail
import com.justneel.golfrangefinder.phone.rounddetail.RoundDetailUI
import com.justneel.golfrangefinder.phone.rounddetail.RoundDetailViewState
import com.justneel.golfrangefinder.phone.rounddetail.ShotRow
import com.justneel.golfrangefinder.phone.rounds.ClubStatsRow
import com.justneel.golfrangefinder.phone.rounds.RoundsData
import com.justneel.golfrangefinder.phone.rounds.RoundsUI
import com.justneel.golfrangefinder.phone.rounds.RoundsViewState
import com.justneel.golfrangefinder.phone.settings.SettingsUI
import com.justneel.golfrangefinder.phone.settings.SettingsViewState
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.round.HoleScore
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.Shot
import com.justneel.golfrangefinder.shared.round.ShotRating

@PreviewTest
@Preview(name = "Club bag", device = PHONE)
@Composable
fun ClubBagScreen() {
    val items = ClubBag.Default.clubs.map { BagItem(it, inBag = it.id != "4h" && it.id != "gw") }
    PhonePreview { BagUI(unused()).Content(BagViewState(items = items)) }
}

private fun shot(hole: Int, stroke: Int, club: String, rating: ShotRating, yards: Int?) =
    Shot(hole, stroke, club, rating, LatLng(0.0, 0.0), 0L, yards)

private val rounds = listOf(
    Round(
        id = "r2", courseId = 1L, courseName = "Buchanan Fields Golf Course", startedAtMs = 1_759_500_000_000L,
        holes = listOf(
            HoleScore(1, listOf(shot(1, 1, "driver", ShotRating.Good, 245), shot(1, 2, "8i", ShotRating.Good, 120)), putts = 2),
            HoleScore(2, listOf(shot(2, 1, "driver", ShotRating.Bad, 180), shot(2, 2, "6i", ShotRating.Good, 150), shot(2, 3, "pw", ShotRating.Good, 90)), putts = 2),
        ),
    ),
    Round(
        id = "r1", courseId = 1L, courseName = "Buchanan Fields Golf Course", startedAtMs = 1_759_000_000_000L,
        holes = listOf(HoleScore(1, listOf(shot(1, 1, "driver", ShotRating.Good, 238)), putts = 3)),
    ),
)

@PreviewTest
@Preview(name = "Rounds", device = PHONE)
@Composable
fun RoundsHistory() {
    val stats = listOf(
        ClubStatsRow("Driver", goodCount = 6, goodAverageYards = 241, badCount = 2, badAverageYards = 182),
        ClubStatsRow("6 Iron", goodCount = 3, goodAverageYards = 151, badCount = 1, badAverageYards = 128),
        ClubStatsRow("8 Iron", goodCount = 4, goodAverageYards = 133, badCount = 0, badAverageYards = null),
    )
    PhonePreview { RoundsUI(unused()).Content(RoundsViewState(data = Success(RoundsData(rounds, stats)))) }
}

@PreviewTest
@Preview(name = "Rounds, none yet", device = PHONE)
@Composable
fun RoundsEmpty() {
    PhonePreview { RoundsUI(unused()).Content(RoundsViewState(data = Success(RoundsData(emptyList(), emptyList())))) }
}

@PreviewTest
@Preview(name = "Round detail", device = PHONE)
@Composable
fun RoundDetailScreen() {
    val detail = RoundDetail(
        courseName = "Buchanan Fields Golf Course",
        totalStrokes = 9,
        holes = listOf(
            HoleResultRow(
                holeRef = 1, strokes = 4, putts = 2,
                shots = listOf(ShotRow(1, "Driver", 245, ShotRating.Good), ShotRow(2, "8 Iron", 120, ShotRating.Good)),
            ),
            HoleResultRow(
                holeRef = 2, strokes = 5, putts = 2,
                shots = listOf(ShotRow(1, "Driver", 180, ShotRating.Bad), ShotRow(2, "6 Iron", 150, ShotRating.Good), ShotRow(3, "Pitching Wedge", null, ShotRating.Good)),
            ),
        ),
    )
    PhonePreview { RoundDetailUI(unused(), onBack = {}).Content(RoundDetailViewState(detail = Success(detail))) }
}

@PreviewTest
@Preview(name = "Settings, debug build", device = PHONE)
@Composable
fun SettingsWithServer() {
    PhonePreview {
        SettingsUI(unused()).Content(
            SettingsViewState(showDebug = true, simulateLocation = true, baseUrl = "http://192.168.1.20:8099", token = "devtoken", loaded = true, connection = Success(Unit)),
        )
    }
}

@PreviewTest
@Preview(name = "Settings, debug build, connection failed", device = PHONE)
@Composable
fun SettingsWithServerFailed() {
    PhonePreview {
        SettingsUI(unused()).Content(
            SettingsViewState(showDebug = true, simulateLocation = true, baseUrl = "http://192.168.1.20:8099", token = "wrong", loaded = true, connection = Fail(RuntimeException("401"))),
        )
    }
}

@PreviewTest
@Preview(name = "Settings, release build", device = PHONE)
@Composable
fun SettingsRelease() {
    PhonePreview { SettingsUI(unused()).Content(SettingsViewState(watchEnabled = true, rateHits = false)) }
}
