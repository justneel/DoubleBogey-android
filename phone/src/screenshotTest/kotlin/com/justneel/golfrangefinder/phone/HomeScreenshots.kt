package com.justneel.golfrangefinder.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.phone.home.HomeStats
import com.justneel.golfrangefinder.phone.home.HomeUI
import com.justneel.golfrangefinder.phone.home.HomeViewState
import com.justneel.golfrangefinder.phone.home.LiveRound
import com.justneel.golfrangefinder.phone.home.RecentRound
import com.justneel.golfrangefinder.phone.ui.BottomTab
import com.justneel.golfrangefinder.phone.ui.GolfBottomBar

private val recent = listOf(
    RecentRound("r1", "Buchanan Fields", 1_759_400_000_000L, holes = 9, strokes = 42, putts = 17, scoreToPar = 6),
    RecentRound("r2", "Buchanan Fields", 1_758_800_000_000L, holes = 9, strokes = 39, putts = 15, scoreToPar = 3),
)

private val stats = HomeStats(averageStrokes = 41.7, bestStrokes = 38, bestToPar = 2, roundsThisYear = 12)

/** The screen above the bottom bar, as the app lays it out. */
@Composable
private fun WithBottomBar(tab: BottomTab, roundInProgress: Boolean = false, content: @Composable () -> Unit) = PhonePreview {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { content() }
        GolfBottomBar(selected = tab, onTab = {}, onPlay = {}, roundInProgress = roundInProgress)
    }
}

private fun home() = HomeUI(unused(), onResumeRound = {}, onRoundFinished = {}, onOpenRound = {}, onSeeAllRounds = {})

@PreviewTest
@Preview(name = "Home, no round in progress", device = PHONE)
@Composable
fun HomeWithRounds() = WithBottomBar(BottomTab.Home) {
    home().Content(HomeViewState(loading = false, watchConnected = true, stats = stats, recentRounds = recent))
}

@PreviewTest
@Preview(name = "Home, round in progress", device = PHONE)
@Composable
fun HomeRoundInProgress() = WithBottomBar(BottomTab.Home, roundInProgress = true) {
    home().Content(
        HomeViewState(
            loading = false, watchConnected = true, stats = stats, recentRounds = recent,
            liveRound = LiveRound("Buchanan Fields", holeRef = 4, par = 4, holesDone = 3, strokes = 13, putts = 5, scoreToPar = 2),
        ),
    )
}

@PreviewTest
@Preview(name = "Home, first launch", device = PHONE)
@Composable
fun HomeFirstLaunch() = WithBottomBar(BottomTab.Home) { home().Content(HomeViewState(loading = false)) }

@PreviewTest
@Preview(name = "Home, watch off", device = PHONE)
@Composable
fun HomeWatchOff() = WithBottomBar(BottomTab.Home) {
    home().Content(HomeViewState(loading = false, watchEnabled = false, stats = stats, recentRounds = recent))
}
