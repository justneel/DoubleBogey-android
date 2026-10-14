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
import com.justneel.golfrangefinder.shared.round.ClubStats
import com.justneel.golfrangefinder.shared.round.SwingFilter
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.round.HoleScore
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.Shot
import com.justneel.golfrangefinder.shared.round.ShotRating

private val realRounds = listOf(Fixtures.round)

private val sampleBag = Fixtures.bag.clubs.map { BagClub(it, ClubReport.of(it.id, realRounds).averageYards) }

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

private val sevenIron = Fixtures.club("7i")!!

@PreviewTest
@Preview(name = "Club detail", device = PHONE)
@Composable
fun ClubDetailScreen() {
    PhonePreview { ClubDetailUI(unused(), onBack = {}).Content(ClubDetailViewState(sevenIron, ClubReport.of("7i", realRounds), rateHits = true, loaded = true)) }
}

private val wedgeWithSwings = com.justneel.golfrangefinder.shared.club.Club("pw", "Pitching Wedge", "PW", 120)
    .withSwing("Half swing", 80).withSwing("Shortened half swing", 60).withSwing("Mini swing", 40)

/** The real round's pitching wedge shots, with the last two taken as half swings. */
private val wedgeRounds = listOf(
    Fixtures.round.copy(
        holes = Fixtures.round.holes.map { hole ->
            hole.copy(shots = hole.shots.map { if (it.clubId == "pw" && it.holeRef >= 15) it.copy(swingId = "half-swing") else it })
        },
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

private val rounds = listOf(Fixtures.round)

@PreviewTest
@Preview(name = "Rounds", device = PHONE)
@Composable
fun RoundsHistory() {
    val stats = ClubStats.compute(rounds.flatMap { it.allShots }).let { byClub ->
        Fixtures.bag.clubs.mapNotNull { club ->
            byClub[ClubStats.key(club.id)]?.let { ClubStatsRow(club.name, it.goodCount, it.goodAverageYards, it.badCount, it.badAverageYards) }
        }
    }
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
    val round = Fixtures.round
    val detail = RoundDetail(
        roundId = round.id,
        courseName = round.courseName,
        totalStrokes = round.totalStrokes,
        holes = round.holes.map { hole ->
            HoleResultRow(
                holeRef = hole.holeRef, strokes = hole.strokes, putts = hole.putts, penalties = hole.penalties,
                shots = hole.shots.map { ShotRow(it.strokeNumber, Fixtures.club(it.clubId)?.name ?: it.clubId, it.distanceYards, it.rating) },
            )
        },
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
