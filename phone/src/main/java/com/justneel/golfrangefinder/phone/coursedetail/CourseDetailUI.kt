package com.justneel.golfrangefinder.phone.coursedetail

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.Async
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.round.session.RoundInProgressException
import com.justneel.golfrangefinder.phone.Success

/** What OpenStreetMap has mapped for each hole of a course. The watch needs the greens to measure distances. */
@OptIn(ExperimentalMaterial3Api::class)
class CourseDetailUI(
    private val viewModel: CourseDetailViewModel,
    private val onBack: () -> Unit,
    private val onRoundStarted: () -> Unit = {},
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(state.startRound) {
            if (state.startRound is Success) {
                onRoundStarted()
                viewModel.onRoundStartHandled()
            }
        }
        Content(state)
    }

    @Composable
    fun Content(state: CourseDetailViewState) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text((state.detail() as? CourseDetail)?.name ?: stringResource(R.string.course)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (val detail = state.detail) {
                    is Success -> Holes(detail(), state)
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
    private fun Holes(detail: CourseDetail, state: CourseDetailViewState) {
        LazyColumn {
            item {
                val coverage = detail.coverage
                ListItem(
                    headlineContent = {
                        Text(
                            if (coverage.isPlayable) stringResource(R.string.ready_for_the_watch) else stringResource(R.string.missing_greens),
                            color = if (coverage.isPlayable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    },
                    supportingContent = {
                        Text(
                            stringResource(
                                R.string.coverage_summary,
                                coverage.holesWithGreen, coverage.holes.size, coverage.holesWithPin, coverage.totalBunkers,
                            ),
                        )
                    },
                )
                StartRound(state, detail.tees)
                HorizontalDivider(Modifier.padding(top = 8.dp))
            }
            items(detail.holes, key = { it.ref }) { hole ->
                ListItem(
                    overlineContent = { Text(stringResource(R.string.hole_number, hole.ref)) },
                    headlineContent = { Text(stringResource(R.string.yards, hole.yards)) },
                    supportingContent = { Text(features(hole)) },
                )
            }
        }
    }

    @Composable
    private fun StartRound(state: CourseDetailViewState, tees: List<TeeChoice>) {
        val previousHole = stringResource(R.string.previous_hole)
        val nextHole = stringResource(R.string.next_hole)
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.starting_hole), Modifier.weight(1f))
            OutlinedButton(onClick = { viewModel.onStartingHoleChanged(-1) }) {
                Text("−", Modifier.semantics { contentDescription = previousHole })
            }
            Text(state.startingHole.toString(), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = { viewModel.onStartingHoleChanged(1) }) {
                Text("+", Modifier.semantics { contentDescription = nextHole })
            }
        }
        if (tees.isNotEmpty()) {
            Text(stringResource(R.string.tees), Modifier.padding(start = 16.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge)
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tees.forEach { tee ->
                    FilterChip(
                        selected = tee.id == state.teeId,
                        onClick = { viewModel.onTeeSelected(tee.id) },
                        label = { Text(teeLabel(tee)) },
                    )
                }
            }
        }
        Button(
            onClick = viewModel::startRound,
            enabled = state.startRound !is Loading,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.start_round))
        }
        val error = (state.startRound as? Fail)?.error
        when {
            error is RoundInProgressException ->
                Text(stringResource(R.string.round_already_in_progress), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
            error != null ->
                Text(stringResource(R.string.start_round_failed), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
        }
    }

    @Composable
    private fun teeLabel(tee: TeeChoice): String {
        val name = if (tee.gender == "w") stringResource(R.string.tee_womens, tee.name) else tee.name
        val yards = tee.totalYards?.let { stringResource(R.string.tee_yards, it) }
        val par = tee.par?.let { stringResource(R.string.tee_par, it) }
        return listOfNotNull(name, yards, par).joinToString(" · ")
    }

    @Composable
    private fun features(hole: HoleRow): String {
        val parts = buildList {
            add(stringResource(if (hole.hasGreen) R.string.feature_green else R.string.feature_no_green))
            if (hole.hasPin) add(stringResource(R.string.feature_pin))
            if (hole.hasFairway) add(stringResource(R.string.feature_fairway))
            if (hole.bunkers > 0) add(pluralStringResource(R.plurals.feature_bunkers, hole.bunkers, hole.bunkers))
            if (hole.water > 0) add(stringResource(R.string.feature_water))
            if (hole.bends > 0) add(pluralStringResource(R.plurals.feature_doglegs, hole.bends, hole.bends))
        }
        return parts.joinToString(" · ")
    }
}
