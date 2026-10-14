package com.justneel.golfrangefinder.phone.rounddetail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.shared.round.ShotRating

/** One round, hole by hole: each shot's club, distance, and rating. */
@OptIn(ExperimentalMaterial3Api::class)
class RoundDetailUI(
    private val viewModel: RoundDetailViewModel,
    private val onBack: () -> Unit,
    private val onReplay: (roundId: String) -> Unit = {},
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: RoundDetailViewState) {
        // Deleting the round leaves nothing to show.
        LaunchedEffect(state.deleted) { if (state.deleted) onBack() }
        var confirmingDelete by remember { mutableStateOf(false) }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text((state.detail() as? RoundDetail)?.courseName ?: stringResource(R.string.round)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (val detail = state.detail) {
                    is Success -> Holes(detail(), onDelete = { confirmingDelete = true })
                    is Fail -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.something_went_wrong))
                        Button(onClick = viewModel::load) { Text(stringResource(R.string.try_again)) }
                    }
                    else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
            }
            if (confirmingDelete) {
                AlertDialog(
                    onDismissRequest = { confirmingDelete = false },
                    title = { Text(stringResource(R.string.round_delete_title)) },
                    text = { Text(stringResource(R.string.round_delete_message)) },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmingDelete = false
                            viewModel.delete()
                        }) { Text(stringResource(R.string.round_delete_confirm), color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
        }
    }

    @Composable
    private fun Holes(detail: RoundDetail, onDelete: () -> Unit) {
        LazyColumn {
            item {
                Text(
                    pluralStringResource(R.plurals.round_strokes, detail.totalStrokes, detail.totalStrokes, detail.holes.size),
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            item {
                Button(onClick = { onReplay(detail.roundId) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(stringResource(R.string.replay_round))
                }
            }
            items(detail.holes, key = { it.holeRef }) { hole ->
                ListItem(
                    overlineContent = { Text(stringResource(R.string.hole_number, hole.holeRef)) },
                    headlineContent = { Text(pluralStringResource(R.plurals.round_strokes_short, hole.strokes, hole.strokes)) },
                    supportingContent = {
                        Column {
                            hole.shots.forEach { shot ->
                                Text(
                                    stringResource(
                                        R.string.shot_line,
                                        shot.strokeNumber,
                                        shot.clubName,
                                        shot.distanceYards?.let { stringResource(R.string.yards, it) } ?: stringResource(R.string.distance_unknown),
                                    ) + " · " + stringResource(if (shot.rating == ShotRating.Good) R.string.good_hit else R.string.bad_hit),
                                    color = if (shot.rating == ShotRating.Good) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(stringResource(R.string.putts_count, hole.putts))
                            if (hole.penalties > 0) Text(pluralStringResource(R.plurals.penalty_strokes_count, hole.penalties, hole.penalties))
                        }
                    },
                )
            }
            item {
                FilledTonalButton(onClick = onDelete, Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(stringResource(R.string.round_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
