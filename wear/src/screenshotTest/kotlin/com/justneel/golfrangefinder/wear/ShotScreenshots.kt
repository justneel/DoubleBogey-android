package com.justneel.golfrangefinder.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.wear.round.ClubPickerUI
import com.justneel.golfrangefinder.wear.round.ConfirmShotUI
import com.justneel.golfrangefinder.wear.round.ConfirmState
import com.justneel.golfrangefinder.wear.round.ConfirmStep
import com.justneel.golfrangefinder.wear.round.GreenUI
import com.justneel.golfrangefinder.wear.round.PenaltyUI
import com.justneel.golfrangefinder.wear.round.RatingUI
import com.justneel.golfrangefinder.wear.round.SwingOption
import com.justneel.golfrangefinder.wear.round.SwingPickerUI

@PreviewTest
@Preview(name = "Which club", device = ROUND_WATCH)
@Composable
fun WhichClub() {
    WatchPreview {
        ClubPickerUI(
            confirm = ConfirmState(step = ConfirmStep.Club, clubs = Fixtures.clubs, suggestedClubId = "7i"),
            onClubSelected = {},
            onNotAShot = {},
        )
    }
}

private val clubsWithWedgeSwings = Fixtures.clubs.map {
    if (it.id == "pw") {
        it.copy(carryYards = 120, swings = listOf(SwingOption("half-swing", "Half swing", 80), SwingOption("shortened-half", "Shortened half swing", 60), SwingOption("mini-swing", "Mini swing", 40)))
    } else {
        it
    }
}

@PreviewTest
@Preview(name = "Which swing", device = ROUND_WATCH)
@Composable
fun WhichSwing() {
    WatchPreview {
        SwingPickerUI(
            confirm = ConfirmState(
                step = ConfirmStep.Swing, clubs = clubsWithWedgeSwings, suggestedClubId = "pw", suggestedSwingId = "half-swing",
                selectedClub = clubsWithWedgeSwings.first { it.id == "pw" },
            ),
            onSwingSelected = {},
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "How was the hit, with a swing", device = ROUND_WATCH)
@Composable
fun HowWasTheHitWithASwing() {
    WatchPreview {
        RatingUI(
            confirm = ConfirmState(
                step = ConfirmStep.Rating, clubs = clubsWithWedgeSwings, suggestedClubId = "pw",
                selectedClub = clubsWithWedgeSwings.first { it.id == "pw" },
                selectedSwing = SwingOption("half-swing", "Half swing", 80),
            ),
            onRated = {},
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Confirm the shot, rating off", device = ROUND_WATCH)
@Composable
fun ConfirmTheShotRatingOff() {
    WatchPreview {
        ConfirmShotUI(
            confirm = ConfirmState(step = ConfirmStep.Rating, clubs = Fixtures.clubs, suggestedClubId = "7i", selectedClub = Fixtures.clubs.first { it.id == "7i" }, rateHits = false),
            onSave = {},
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Confirm the shot with a swing, rating off, small watch", device = "id:wearos_small_round")
@Composable
fun ConfirmTheShotWithASwingRatingOffSmallWatch() {
    WatchPreview {
        ConfirmShotUI(
            confirm = ConfirmState(
                step = ConfirmStep.Rating, clubs = clubsWithWedgeSwings, suggestedClubId = "pw", selectedClub = clubsWithWedgeSwings.first { it.id == "pw" },
                selectedSwing = SwingOption("half-swing", "Half swing", 80), rateHits = false,
            ),
            onSave = {},
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "How was the hit", device = ROUND_WATCH)
@Composable
fun HowWasTheHit() {
    WatchPreview {
        RatingUI(
            confirm = ConfirmState(
                step = ConfirmStep.Rating, clubs = Fixtures.clubs, suggestedClubId = "7i",
                selectedClub = Fixtures.clubs.first { it.id == "7i" },
            ),
            onRated = {},
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "On the green, with a penalty", device = ROUND_WATCH)
@Composable
fun OnTheGreenWithAPenalty() {
    WatchPreview { GreenUI(holeRef = 4, par = 4, recordedShots = 3, suggestedPutts = 2, penaltyStrokes = 2, onSave = { _, _, _ -> }) }
}

@PreviewTest
@Preview(name = "On the green, penalty page", device = ROUND_WATCH)
@Composable
fun OnTheGreenPenaltyPage() {
    WatchPreview { GreenUI(holeRef = 4, par = 4, recordedShots = 3, suggestedPutts = 2, penaltyStrokes = 2, initialPage = 1, onSave = { _, _, _ -> }) }
}

@PreviewTest
@Preview(name = "On the green, penalty page, small watch", device = "id:wearos_small_round")
@Composable
fun OnTheGreenPenaltyPageSmallWatch() {
    WatchPreview { GreenUI(holeRef = 18, par = 4, recordedShots = 3, suggestedPutts = 2, penaltyStrokes = 2, initialPage = 1, onSave = { _, _, _ -> }) }
}

@PreviewTest
@Preview(name = "Add penalty strokes", device = ROUND_WATCH)
@Composable
fun AddPenaltyStrokes() {
    WatchPreview { PenaltyUI(onAdd = {}) }
}

@PreviewTest
@Preview(name = "On the green", device = ROUND_WATCH)
@Composable
fun OnTheGreen() {
    WatchPreview { GreenUI(holeRef = 4, par = 4, recordedShots = 3, suggestedPutts = 2, onSave = { _, _, _ -> }) }
}
