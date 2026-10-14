package com.justneel.golfrangefinder.phone

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.phone.bag.BagClub
import com.justneel.golfrangefinder.phone.bag.CategoryOption
import com.justneel.golfrangefinder.phone.bag.ClubDetailUI
import com.justneel.golfrangefinder.phone.bag.ClubDetailViewState
import com.justneel.golfrangefinder.phone.bag.ClubPicker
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
import com.justneel.golfrangefinder.phone.licenses.LicensesUI
import com.justneel.golfrangefinder.phone.settings.SettingsUI
import com.justneel.golfrangefinder.phone.settings.SettingsViewState
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.club.ClubCatalog
import com.justneel.golfrangefinder.shared.club.ClubCategory
import com.justneel.golfrangefinder.shared.round.ClubReport
import com.justneel.golfrangefinder.shared.round.SwingFilter
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.round.HoleScore
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.Shot
import com.justneel.golfrangefinder.shared.round.ShotRating

private val sampleBag = ClubBag.Default.clubs.map { BagClub(it, averageYards = if (it.id in setOf("driver", "7i", "pw")) it.typicalCarryYards - 8 else null) }

@PreviewTest
@Preview(name = "Club bag", device = PHONE)
@Composable
fun ClubBagScreen() {
    PhonePreview { BagUI(unused(), onClubClick = {}).Content(BagViewState(clubs = sampleBag)) }
}

@PreviewTest
@Preview(name = "Club bag, adding: groups", device = PHONE)
@Composable
fun ClubBagAddingGroups() {
    val categories = ClubCategory.entries.map { CategoryOption(it, available = if (it == ClubCategory.Putter) 1 else 4) }
    PhonePreview { BagUI(unused(), onClubClick = {}).PickerContent(ClubPicker(categories = categories)) }
}

@PreviewTest
@Preview(name = "Club bag, adding: woods", device = PHONE)
@Composable
fun ClubBagAddingWoods() {
    val woods = ClubCatalog.clubs(ClubCategory.Woods).filter { it.id != "driver" && it.id != "3w" && it.id != "5w" }
    PhonePreview { BagUI(unused(), onClubClick = {}).PickerContent(ClubPicker(category = ClubCategory.Woods, clubs = woods)) }
}

private val sevenIron = ClubBag.Default.find("7i")!!

private val sevenIronRounds = listOf(
    Round(
        id = "r1", courseId = 1L, courseName = "Buchanan Fields Golf Course", startedAtMs = 1_759_000_000_000L,
        holes = listOf(
            HoleScore(3, listOf(Shot(3, 1, "7i", ShotRating.Good, LatLng(0.0, 0.0), 0L, 152), Shot(3, 2, "7i", ShotRating.Bad, LatLng(0.0, 0.0), 0L, 118)), putts = 2),
            HoleScore(7, listOf(Shot(7, 1, "7i", ShotRating.Good, LatLng(0.0, 0.0), 0L, 158)), putts = 2),
        ),
    ),
)

@PreviewTest
@Preview(name = "Club detail", device = PHONE)
@Composable
fun ClubDetailScreen() {
    PhonePreview { ClubDetailUI(unused(), onBack = {}).Content(ClubDetailViewState(sevenIron, ClubReport.of("7i", sevenIronRounds), rateHits = true, loaded = true)) }
}

private val wedgeWithSwings = com.justneel.golfrangefinder.shared.club.Club("pw", "Pitching Wedge", "PW", 120)
    .withSwing("Half swing", 80).withSwing("Shortened half swing", 60).withSwing("Mini swing", 40)

private val wedgeRounds = listOf(
    Round(
        id = "r1", courseId = 1L, courseName = "Buchanan Fields Golf Course", startedAtMs = 1_759_000_000_000L,
        holes = listOf(
            HoleScore(
                3,
                listOf(
                    Shot(3, 1, "pw", ShotRating.Good, LatLng(0.0, 0.0), 0L, 118),
                    Shot(3, 2, "pw", ShotRating.Good, LatLng(0.0, 0.0), 0L, 78, swingId = "half-swing"),
                    Shot(3, 3, "pw", ShotRating.Bad, LatLng(0.0, 0.0), 0L, 70, swingId = "half-swing"),
                ),
                putts = 2,
            ),
        ),
    ),
)

@PreviewTest
@Preview(name = "Club detail, with swings", device = PHONE)
@Composable
fun ClubDetailWithSwings() {
    PhonePreview {
        ClubDetailUI(unused(), onBack = {}).Content(
            ClubDetailViewState(
                wedgeWithSwings, ClubReport.of("pw", wedgeRounds, SwingFilter.Only("half-swing")), SwingFilter.Only("half-swing"), rateHits = true, loaded = true,
            ),
        )
    }
}

@PreviewTest
@Preview(name = "Club detail, no shots", device = PHONE)
@Composable
fun ClubDetailNoShots() {
    PhonePreview { ClubDetailUI(unused(), onBack = {}).Content(ClubDetailViewState(sevenIron, ClubReport.of("7i", emptyList()), rateHits = true, loaded = true)) }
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
        roundId = "r2",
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
fun SettingsDebugBuild() {
    PhonePreview {
        SettingsUI(unused()).Content(
            SettingsViewState(showDebug = true, simulateLocation = true, recordSwingData = true),
        )
    }
}

@PreviewTest
@Preview(name = "Settings, release build", device = PHONE)
@Composable
fun SettingsRelease() {
    PhonePreview { SettingsUI(unused()).Content(SettingsViewState(watchEnabled = true, rateHits = false)) }
}

@PreviewTest
@Preview(name = "Licenses and attributions", device = PHONE)
@Composable
fun LicensesScreen() {
    PhonePreview { LicensesUI(onBack = {}).Content() }
}
