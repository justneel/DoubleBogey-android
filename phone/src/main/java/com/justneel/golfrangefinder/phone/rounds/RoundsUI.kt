package com.justneel.golfrangefinder.phone.rounds

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.Success
import java.text.DateFormat
import java.util.Date

/** Rounds from the watch, and how far each club goes on good and bad hits. */
@OptIn(ExperimentalMaterial3Api::class)
class RoundsUI(
    private val viewModel: RoundsViewModel,
    private val onRoundClick: (roundId: String) -> Unit = {},
) {

    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        // A round deleted from its detail screen is gone from the list when this screen comes back.
        LifecycleResumeEffect(Unit) {
            viewModel.load()
            onPauseOrDispose {}
        }
        Content(state)
    }

    @Composable
    fun Content(state: RoundsViewState) {
        Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.rounds)) }) }) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (val data = state.data) {
                    is Success -> if (data().rounds.isEmpty()) {
                        Text(stringResource(R.string.no_rounds), Modifier.align(Alignment.Center).padding(24.dp))
                    } else {
                        Content(data())
                    }
                    is Fail -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.something_went_wrong))
                        Button(onClick = viewModel::load) { Text(stringResource(R.string.try_again)) }
                    }
                    else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
            }
        }
    }

    @Composable
    private fun Content(data: RoundsData) {
        val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)
        LazyColumn {
            if (data.clubStats.isNotEmpty()) {
                item { Text(stringResource(R.string.club_distances), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium) }
                items(data.clubStats, key = { it.clubName }) { row ->
                    ListItem(
                        headlineContent = { Text(row.clubName) },
                        supportingContent = {
                            Column {
                                Text(
                                    pluralStringResource(R.plurals.good_hits, row.goodCount, row.goodAverageYards?.toString() ?: "–", row.goodCount),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    pluralStringResource(R.plurals.bad_hits, row.badCount, row.badAverageYards?.toString() ?: "–", row.badCount),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        },
                    )
                }
            }
            item { Text(stringResource(R.string.round_history), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium) }
            items(data.rounds, key = { it.id }) { round ->
                ListItem(
                    modifier = Modifier.clickable { onRoundClick(round.id) },
                    overlineContent = { Text(dateFormat.format(Date(round.startedAtMs))) },
                    headlineContent = { Text(round.courseName ?: stringResource(R.string.unnamed_course)) },
                    supportingContent = {
                        Text(
                            pluralStringResource(R.plurals.round_strokes, round.totalStrokes, round.totalStrokes, round.holes.size),
                        )
                    },
                )
            }
        }
    }
}
