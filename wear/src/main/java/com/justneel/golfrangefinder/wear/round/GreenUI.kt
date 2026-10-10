package com.justneel.golfrangefinder.wear.round

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.justneel.golfrangefinder.wear.R

/**
 * On the green: asks how many shots it took to get here, starting from the shots the watch recorded, and how many putts. A
 * shot the watch missed is added by raising the shots.
 */
@Composable
fun GreenUI(
    holeRef: Int,
    par: Int?,
    recordedShots: Int,
    suggestedPutts: Int,
    onSave: (putts: Int, strokeAdjustment: Int) -> Unit,
) {
    ScoreCountersUI(
        key = holeRef,
        title = if (par != null) stringResource(R.string.hole_and_par, holeRef, par) else stringResource(R.string.hole_number, holeRef),
        initialShots = recordedShots,
        initialPutts = suggestedPutts,
        onSave = { shots, putts -> onSave(putts, shots - recordedShots) },
    )
}
