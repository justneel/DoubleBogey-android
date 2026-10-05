package com.justneel.golfrangefinder.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.wear.round.ClubPickerUI
import com.justneel.golfrangefinder.wear.round.ConfirmState
import com.justneel.golfrangefinder.wear.round.ConfirmStep
import com.justneel.golfrangefinder.wear.round.GreenUI
import com.justneel.golfrangefinder.wear.round.RatingUI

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
@Preview(name = "On the green", device = ROUND_WATCH)
@Composable
fun OnTheGreen() {
    WatchPreview { GreenUI(holeRef = 4, par = 4, recordedShots = 3, suggestedPutts = 2, onSave = { _, _ -> }) }
}
