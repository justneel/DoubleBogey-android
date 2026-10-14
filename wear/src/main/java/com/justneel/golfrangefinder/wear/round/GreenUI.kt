package com.justneel.golfrangefinder.wear.round

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.justneel.golfrangefinder.wear.R

/**
 * On the green: asks how many shots it took to get here, starting from the shots the watch recorded, how many putts. Swiping to the
 * right has the penalty strokes. A shot the watch missed is added by raising the shots.
 */
@Composable
fun GreenUI(
    holeRef: Int,
    par: Int?,
    recordedShots: Int,
    suggestedPutts: Int,
    /** The penalty strokes already added on the hole. The counter starts there, and the player can change it. */
    penaltyStrokes: Int = 0,
    initialPage: Int = 0,
    onSave: (putts: Int, strokeAdjustment: Int, penalties: Int) -> Unit,
) {
    ScoreCountersUI(
        key = holeRef,
        title = if (par != null) stringResource(R.string.hole_and_par, holeRef, par) else stringResource(R.string.hole_number, holeRef),
        initialShots = recordedShots,
        initialPutts = suggestedPutts,
        initialPenalties = penaltyStrokes,
        initialPage = initialPage,
        onSave = { shots, putts, penalties -> onSave(putts, shots - recordedShots, penalties) },
    )
}
