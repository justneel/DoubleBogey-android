package com.justneel.golfrangefinder.wear.round

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.wear.R
import kotlin.math.abs

/**
 * The score so far, hole by hole, during the round. A hole before the one being played can be tapped to fix its score,
 * or to enter one that was skipped.
 */
@Composable
fun ScorecardUI(rows: List<ScorecardRow>, onEdit: (holeRef: Int) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val listState = rememberTransformingLazyColumnState()
    val played = rows.filter { it.strokes != null }
    val strokes = played.sumOf { it.strokes ?: 0 }
    val toPar = strokes - played.sumOf { it.par }
    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item { ListHeader { Text(stringResource(R.string.scorecard_title)) } }
            item {
                Text(
                    stringResource(R.string.scorecard_totals, strokes, signed(toPar)),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    pluralStringResource(R.plurals.scorecard_through, played.size, played.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = GolfColors.Muted,
                )
            }
            items(rows.size) { i ->
                val row = rows[i]
                Button(
                    onClick = { onEdit(row.holeRef) },
                    enabled = row.editable,
                    modifier = Modifier.fillMaxWidth(),
                    // Holes whose score can be fixed look like buttons. The hole being played and those to come are plain.
                    colors = if (row.editable) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.outlinedButtonColors(),
                    label = { Text(stringResource(R.string.hole_number, row.holeRef)) },
                    secondaryLabel = {
                        Text(
                            when (row.status) {
                                RowStatus.Played -> stringResource(R.string.scorecard_row_played, row.strokes ?: 0, row.par)
                                RowStatus.Skipped -> stringResource(R.string.scorecard_row_skipped, row.par)
                                RowStatus.Current -> stringResource(R.string.scorecard_row_current, row.par)
                                RowStatus.Upcoming -> stringResource(R.string.scorecard_row_upcoming, row.par)
                            },
                        )
                    },
                )
            }
        }
    }
}

/** A score against par: E, +2, or −1. */
private fun signed(n: Int) = when {
    n == 0 -> "E"
    n > 0 -> "+$n"
    else -> "−${abs(n)}"
}
