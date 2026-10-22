package com.maphack.doublebogey.wear.round

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.maphack.doublebogey.wear.R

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
    /** The untracked shots already added on the hole, which count as shots to the green. The counter starts at the recorded ones plus these. */
    untrackedShots: Int = 0,
    /** The penalty strokes already added on the hole. The counter starts there, and the player can change it. */
    penaltyStrokes: Int = 0,
    initialPage: Int = 0,
    onSave: (putts: Int, strokeAdjustment: Int, penalties: Int) -> Unit,
) {
    ScoreCountersUI(
        key = holeRef,
        title = if (par != null) stringResource(R.string.hole_and_par, holeRef, par) else stringResource(R.string.hole_number, holeRef),
        initialShots = recordedShots + untrackedShots,
        initialPutts = suggestedPutts,
        initialPenalties = penaltyStrokes,
        initialPage = initialPage,
        onSave = { shots, putts, penalties -> onSave(putts, shots - recordedShots, penalties) },
    )
}
