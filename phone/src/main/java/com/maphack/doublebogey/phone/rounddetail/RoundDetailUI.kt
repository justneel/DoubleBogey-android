package com.maphack.doublebogey.phone.rounddetail

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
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
import com.maphack.doublebogey.phone.Fail
import com.maphack.doublebogey.phone.R
import com.maphack.doublebogey.phone.Success
import com.maphack.doublebogey.phone.ui.ScoreMark

/** One round as a list of holes with their strokes. A hole opens its shots on the map. */
@OptIn(ExperimentalMaterial3Api::class)
class RoundDetailUI(
    private val viewModel: RoundDetailViewModel,
    private val onBack: () -> Unit,
    private val onHoleClick: (roundId: String, holeRef: Int) -> Unit = { _, _ -> },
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
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                    if (detail.adjustedStrokes != detail.totalStrokes) {
                        Text(stringResource(R.string.round_counts_as, detail.adjustedStrokes, detail.maxOverPar), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        detail.differential?.let { stringResource(if (detail.nineHole) R.string.round_differential_nine else R.string.round_differential, "%.1f".format(it)) } ?: stringResource(R.string.round_not_rated),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(detail.holes, key = { it.holeRef }) { hole ->
                ListItem(
                    headlineContent = { Text(stringResource(R.string.hole_number, hole.holeRef)) },
                    supportingContent = {
                        Column {
                            hole.par?.let { par -> Text(stringResource(R.string.par_label, par)) }
                            hole.cappedStrokes?.let { Text(stringResource(R.string.hole_counts_as, it), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    },
                    trailingContent = { ScoreMark(hole.strokes, hole.par) },
                    modifier = Modifier.clickable { onHoleClick(detail.roundId, hole.holeRef) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            item {
                FilledTonalButton(onClick = onDelete, Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(stringResource(R.string.round_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
