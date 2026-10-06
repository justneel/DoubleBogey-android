package com.justneel.golfrangefinder.phone.bag

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.ui.SectionTitle
import com.justneel.golfrangefinder.phone.ui.WhiteCard
import com.justneel.golfrangefinder.shared.club.Club
import com.justneel.golfrangefinder.shared.round.ClubReport

private const val CARRY_STEP_YARDS = 5

/** One club: the player's statistics with it, the typical distance, and a button that removes it from the bag. */
class ClubDetailUI(
    private val viewModel: ClubDetailViewModel,
    private val onBack: () -> Unit,
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: ClubDetailViewState) {
        // Deleting the club takes it out of the bag, and there's nothing left to show.
        LaunchedEffect(state.closed, state.loaded) {
            if (state.closed && state.loaded) onBack()
        }
        var confirmingDelete by remember { mutableStateOf(false) }
        val club = state.club
        Scaffold { padding ->
            if (club == null) {
                Box(Modifier.fillMaxSize().padding(padding))
            } else {
                Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Header(club)
                    if (club.id != PUTTER_ID) TypicalDistance(club)
                    Statistics(state.report, state.rateHits)
                    FilledTonalButton(onClick = { confirmingDelete = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.club_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                }
                if (confirmingDelete) {
                    AlertDialog(
                        onDismissRequest = { confirmingDelete = false },
                        title = { Text(stringResource(R.string.club_delete_title, club.name)) },
                        text = { Text(stringResource(R.string.club_delete_message)) },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmingDelete = false
                                viewModel.delete()
                            }) { Text(stringResource(R.string.club_delete_confirm), color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.cancel)) } },
                    )
                }
            }
        }
    }

    @Composable
    private fun Header(club: Club) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClubCircle(club.shortName, size = 64.dp, fontSize = 20.sp)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(club.name, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground)
                    Text(stringResource(kindName(club)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    @Composable
    private fun TypicalDistance(club: Club) {
        WhiteCard {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.club_typical_title), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(stringResource(R.string.club_typical_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalIconButton(onClick = { viewModel.adjustCarry(-CARRY_STEP_YARDS) }) { Text("−", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                Text(stringResource(R.string.yards_value, club.typicalCarryYards), Modifier.padding(horizontal = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                FilledTonalIconButton(onClick = { viewModel.adjustCarry(CARRY_STEP_YARDS) }) { Icon(Icons.Default.Add, stringResource(R.string.club_typical_more)) }
            }
        }
    }

    @Composable
    private fun Statistics(report: ClubReport?, rateHits: Boolean) {
        SectionTitle(stringResource(R.string.club_statistics))
        if (report == null || report.shotCount == 0) {
            WhiteCard { Text(stringResource(R.string.club_no_shots), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            return
        }
        val tiles = buildList {
            report.averageYards?.let { add(Tile(R.string.club_stat_average, stringResource(R.string.yards_value, it))) }
            // With rating off, every shot is a good hit, so the good-hit figures would only repeat the average.
            if (rateHits) report.goodPercent?.let { add(Tile(R.string.club_stat_good_percent, stringResource(R.string.percent_value, it))) }
            report.longestYards?.let { add(Tile(R.string.club_stat_longest, stringResource(R.string.yards_value, it))) }
            report.shortestYards?.let { add(Tile(R.string.club_stat_shortest, stringResource(R.string.yards_value, it))) }
            report.spreadYards?.let { add(Tile(R.string.club_stat_spread, stringResource(R.string.yards_spread, it))) }
            if (rateHits) {
                report.goodAverageYards?.let { add(Tile(R.string.club_stat_good_average, stringResource(R.string.yards_value, it))) }
                report.badAverageYards?.let { add(Tile(R.string.club_stat_bad_average, stringResource(R.string.yards_value, it))) }
            }
            add(Tile(R.string.club_stat_shots, report.shotCount.toString()))
            add(Tile(R.string.club_stat_rounds, report.roundCount.toString()))
        }
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { StatTile(it, Modifier.weight(1f)) }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }

    private class Tile(val label: Int, val value: String)

    @Composable
    private fun StatTile(tile: Tile, modifier: Modifier) {
        WhiteCard(modifier) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(tile.label).uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(tile.value, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
