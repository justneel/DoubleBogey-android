package com.justneel.golfrangefinder.holemap

import androidx.compose.ui.graphics.Color
import com.justneel.golfrangefinder.shared.round.ShotRating

/**
 * The dot at the spot of a shot: green for a good hit and red for a bad one when the player rates their hits, and the
 * standard yellow ([GolfColors.Accent]) for every shot when they don't.
 */
fun shotDot(rating: ShotRating?, rateHits: Boolean): Color = when {
    !rateHits || rating == null -> GolfColors.Accent
    rating == ShotRating.Good -> GolfColors.GoodShotDot
    else -> GolfColors.BadShotDot
}
