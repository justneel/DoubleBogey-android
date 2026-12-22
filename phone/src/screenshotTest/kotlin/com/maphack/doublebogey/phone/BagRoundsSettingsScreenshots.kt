package com.maphack.doublebogey.phone

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.dp
import com.maphack.doublebogey.phone.debug.WatchReportForm
import com.maphack.doublebogey.phone.debug.WatchReportPicture
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.maphack.doublebogey.phone.bag.BagClub
import com.maphack.doublebogey.phone.bag.CategoryOption
import com.maphack.doublebogey.phone.bag.ClubDetailUI
import com.maphack.doublebogey.phone.bag.ClubDetailViewState
import com.maphack.doublebogey.phone.bag.ClubPicker
import com.maphack.doublebogey.phone.bag.BagUI
import com.maphack.doublebogey.phone.bag.BagViewState
import com.maphack.doublebogey.phone.rounddetail.HoleResultRow
import com.maphack.doublebogey.phone.rounddetail.RoundDetail
import com.maphack.doublebogey.phone.rounddetail.RoundDetailUI
import com.maphack.doublebogey.phone.rounddetail.RoundDetailViewState
import com.maphack.doublebogey.phone.rounds.ClubStatsRow
import com.maphack.doublebogey.phone.rounds.RoundsData
import com.maphack.doublebogey.phone.rounds.RoundsUI
import com.maphack.doublebogey.phone.rounds.RoundsViewState
import com.maphack.doublebogey.phone.licenses.LicensesUI
import com.maphack.doublebogey.phone.settings.SettingsUI
import com.maphack.doublebogey.phone.update.UpdateRequiredUI
import com.maphack.doublebogey.phone.update.UpdateRequiredViewState
import com.maphack.doublebogey.phone.settings.SettingsViewState
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.club.ClubCatalog
import com.maphack.doublebogey.shared.club.ClubCategory
import com.maphack.doublebogey.shared.round.ClubReport
import com.maphack.doublebogey.shared.round.ClubStats
import com.maphack.doublebogey.shared.round.SwingFilter
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.round.HoleScore
import com.maphack.doublebogey.shared.round.Round
import com.maphack.doublebogey.shared.round.Shot
import com.maphack.doublebogey.shared.round.ShotRating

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
    PhonePreview { ClubDetailUI(unused(), onBack = {}).Content(ClubDetailViewState(sevenIron, ClubReport.of("7i", realRounds), rateHits = true, hasShots = true, loaded = true)) }
}

private val wedgeWithSwings = com.maphack.doublebogey.shared.club.Club("pw", "Pitching Wedge", "PW", 120)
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
                wedgeWithSwings, ClubReport.of("pw", wedgeRounds, SwingFilter.Only("half-swing")), SwingFilter.Only("half-swing"), rateHits = true, hasShots = true, loaded = true,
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
        holes = round.holes.map { HoleResultRow(it.holeRef, it.par, it.strokes) },
    )
    PhonePreview { RoundDetailUI(unused(), onBack = {}).Content(RoundDetailViewState(detail = Success(detail))) }
}

@PreviewTest
@Preview(name = "Round detail, with a capped hole", device = PHONE)
@Composable
fun RoundDetailCapped() {
    val round = Fixtures.round
    val detail = RoundDetail(
        roundId = round.id,
        courseName = round.courseName,
        totalStrokes = round.totalStrokes + 4,
        holes = round.holes.mapIndexed { index, hole ->
            if (index == 2) HoleResultRow(hole.holeRef, hole.par, hole.strokes + 4, cappedStrokes = hole.strokes + 2) else HoleResultRow(hole.holeRef, hole.par, hole.strokes)
        },
        adjustedStrokes = round.totalStrokes + 2,
        differential = 22.4,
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
    PhonePreview { SettingsUI(unused()).Content(SettingsViewState(watchEnabled = true, rateHits = false, installId = "3f0c2b7e-91d4-4c1a-8e55-2a6b0d9f7c13")) }
}

@PreviewTest
@Preview(name = "Licenses and attributions", device = PHONE)
@Composable
fun LicensesScreen() {
    PhonePreview { LicensesUI(onBack = {}).Content() }
}

/** What the watch's screen looked like, drawn in code: the dark map with a fairway and the player. */
private fun sampleWatchScreenshot(): ImageBitmap {
    val bitmap = ImageBitmap(454, 454)
    val canvas = Canvas(bitmap)
    canvas.drawRect(Rect(0f, 0f, 454f, 454f), Paint().apply { color = Color(0xFF0B2239) })
    canvas.drawRect(Rect(215f, 40f, 300f, 420f), Paint().apply { color = Color(0xFF1B5E3A) })
    canvas.drawCircle(Offset(292f, 400f), 18f, Paint().apply { color = Color.White })
    return bitmap
}

@PreviewTest
@Preview(name = "Screenshot the watch: what is wrong", device = PHONE)
@Composable
fun WatchReportReview() {
    PhonePreview {
        Surface(Modifier.padding(16.dp)) {
            WatchReportForm(WatchReportPicture.Shown(sampleWatchScreenshot()), note = "The 3W recommendation sits on top of the player dot.", onNoteChanged = {})
        }
    }
}

@PreviewTest
@Preview(name = "Screenshot the watch: waiting for the picture", device = PHONE)
@Composable
fun WatchReportWaiting() {
    PhonePreview {
        Surface(Modifier.padding(16.dp)) {
            WatchReportForm(WatchReportPicture.Waiting, note = "The distance to the tee reads 31 but I am at the tee", onNoteChanged = {})
        }
    }
}

@PreviewTest
@Preview(name = "Screenshot the watch: no screenshot", device = PHONE)
@Composable
fun WatchReportNoScreenshot() {
    PhonePreview {
        Surface(Modifier.padding(16.dp)) {
            WatchReportForm(WatchReportPicture.Missing("the app was not on screen for 15 s after the request (the watch screen was off, or another app was showing)"), note = "", onNoteChanged = {})
        }
    }
}

@PreviewTest
@Preview(name = "Update required", device = PHONE)
@Composable
fun UpdateRequired() {
    PhonePreview { UpdateRequiredUI().Content(UpdateRequiredViewState()) }
}
