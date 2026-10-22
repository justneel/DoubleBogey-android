package com.maphack.doublebogey.wear.round

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.maphack.doublebogey.holemap.GolfColors
import com.maphack.doublebogey.wear.R
import kotlin.math.abs

/**
 * The page to the left of the map: every hole with its score, the one being played highlighted. Tapping a later hole makes
 * it the hole in play, tapping the hole in play goes back to the map, and tapping an earlier hole fixes its score, or
 * enters one that was skipped.
 */
@Composable
fun HolesPageUI(rows: List<ScorecardRow>, onSelect: (ScorecardRow) -> Unit, timeText: @Composable () -> Unit = { TimeText() }) {
    val listState = rememberTransformingLazyColumnState()
    val played = rows.filter { it.strokes != null }
    val strokes = played.sumOf { it.strokes ?: 0 }
    // The score reads against par only when every hole played has a known par.
    val toPar = if (played.any { it.par == null }) null else strokes - played.sumOf { it.par ?: 0 }
    val currentIndex = rows.indexOfFirst { it.status == RowStatus.Current }
    // Opens on the hole in play, and follows it when it changes. The header and totals come first in the list.
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) listState.scrollToItem(currentIndex + 2)
    }
    ScreenScaffold(scrollState = listState, timeText = timeText) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item { ListHeader { Text(stringResource(R.string.holes_title)) } }
            item {
                Text(
                    if (toPar != null) stringResource(R.string.scorecard_totals, strokes, signed(toPar)) else stringResource(R.string.scorecard_strokes, strokes),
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
                    onClick = { onSelect(row) },
                    modifier = Modifier.fillMaxWidth(),
                    // The hole in play is filled. The others are tonal, so it stands out.
                    colors = if (row.status == RowStatus.Current) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                    label = { Text(stringResource(R.string.hole_number, row.holeRef)) },
                    secondaryLabel = rowDetail(row)?.let { detail -> { Text(detail) } },
                )
            }
        }
    }
}

/** What the player can do from the page to the right of the map. */
data class RoundActions(
    /** Says the player is at the tee. Null unless the map is still showing the walk to it. */
    val onAtTee: (() -> Unit)? = null,
    val onAddShot: () -> Unit,
    /** Adds a shot that counts as a stroke but has no club or position. */
    val onAddUntrackedShot: (() -> Unit)? = null,
    /** Opens the screen that adds penalty strokes to the hole. */
    val onAddPenalty: () -> Unit,
    val onSaveScore: () -> Unit,
    /** Says the last shot ended where the player stands. Null unless the player is at the green with a shot to finish. */
    val onFinishTracking: (() -> Unit)? = null,
    /** Opens the debug log. Null in release builds. */
    val onOpenDebugLog: (() -> Unit)? = null,
)

/** The page to the right of the map: add a shot, add penalty strokes, and save the score. */
@Composable
fun ActionsPageUI(actions: RoundActions, timeText: @Composable () -> Unit = { TimeText() }) {
    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = listState, timeText = timeText) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item { ListHeader { Text(stringResource(R.string.actions_title)) } }
            actions.onAtTee?.let { atTee -> item { ActionButton(R.string.action_at_tee, atTee) } }
            item { ActionButton(R.string.action_add_shot, actions.onAddShot) }
            actions.onAddUntrackedShot?.let { add -> item { ActionButton(R.string.action_add_untracked_shot, add) } }
            item { ActionButton(R.string.action_add_penalty, actions.onAddPenalty) }
            item { ActionButton(R.string.action_save_score, actions.onSaveScore) }
            actions.onFinishTracking?.let { finish -> item { ActionButton(R.string.action_finish_tracking, finish) } }
            actions.onOpenDebugLog?.let { open -> item { ActionButton(R.string.action_debug_log, open) } }
        }
    }
}

@Composable
private fun ActionButton(label: Int, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors()) {
        Text(stringResource(label))
    }
}

/** What goes under a hole's name: its score and par, or what is known of them. Nothing when a hole not yet played has no known par. */
@Composable
private fun rowDetail(row: ScorecardRow): String? {
    val par = row.par
    return when (row.status) {
        RowStatus.Played -> if (par != null) stringResource(R.string.scorecard_row_played, row.strokes ?: 0, par) else stringResource(R.string.scorecard_row_played_no_par, row.strokes ?: 0)
        RowStatus.Skipped -> if (par != null) stringResource(R.string.scorecard_row_skipped, par) else stringResource(R.string.scorecard_row_skipped_no_par)
        RowStatus.Current -> if (par != null) stringResource(R.string.scorecard_row_current, par) else stringResource(R.string.scorecard_row_current_no_par)
        RowStatus.Upcoming -> par?.let { stringResource(R.string.scorecard_row_upcoming, it) }
    }
}

/** A score against par: E, +2, or −1. */
private fun signed(n: Int) = when {
    n == 0 -> "E"
    n > 0 -> "+$n"
    else -> "−${abs(n)}"
}
