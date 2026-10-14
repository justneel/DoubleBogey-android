package com.justneel.golfrangefinder.wear.summary

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.wear.R
import com.justneel.golfrangefinder.holemap.GolfColors

/** The score for each hole, shown after the round ends. */
class SummaryUI(
    private val viewModel: SummaryViewModel,
    private val onDone: () -> Unit,
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: SummaryViewState) {
        val listState = rememberTransformingLazyColumnState()
        ScreenScaffold(scrollState = listState) { contentPadding ->
            TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
                item { ListHeader { Text(stringResource(R.string.round_summary)) } }
                state.round?.let { round ->
                    item {
                        Text(
                            pluralStringResource(R.plurals.total_strokes, round.totalStrokes, round.totalStrokes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    items(round.holes.size) { i ->
                        val hole = round.holes[i]
                        Text(stringResource(R.string.hole_score, hole.holeRef, hole.strokes), style = MaterialTheme.typography.labelLarge)
                        Text(
                            if (hole.penalties > 0) stringResource(R.string.hole_score_detail_penalty, hole.shots.size, hole.putts, hole.penalties) else stringResource(R.string.hole_score_detail, hole.shots.size, hole.putts),
                            style = MaterialTheme.typography.labelSmall,
                            color = GolfColors.Muted,
                        )
                    }
                }
                item { Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) } }
            }
        }
    }
}
