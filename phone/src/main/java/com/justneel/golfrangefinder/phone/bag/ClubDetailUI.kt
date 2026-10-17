package com.justneel.golfrangefinder.phone.bag

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import com.justneel.golfrangefinder.shared.round.SwingFilter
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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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

/** One club: the player's statistics with it, the typical distance (until shots are tracked), and a menu to reset that distance or remove the club from the bag. */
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
        var addingSwing by remember { mutableStateOf(false) }
        val club = state.club
        Scaffold { padding ->
            if (club == null) {
                Box(Modifier.fillMaxSize().padding(padding))
            } else {
                Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Header(club, canReset = club.id != PUTTER_ID, onReset = { viewModel.resetCarry() }, onDelete = { confirmingDelete = true })
                    if (club.id != PUTTER_ID && !state.hasShots) TypicalDistance(club)
                    if (club.id != PUTTER_ID) Swings(club, onAdd = { addingSwing = true })
                    Statistics(club, state.report, state.swingFilter, state.rateHits)
                }
                if (addingSwing) {
                    AddSwingDialog(club, onDismiss = { addingSwing = false }, onAdd = { name, yards ->
                        addingSwing = false
                        viewModel.addSwing(name, yards)
                    })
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
    private fun Header(club: Club, canReset: Boolean, onReset: () -> Unit, onDelete: () -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                FilledTonalIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    FilledTonalIconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more_options)) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (canReset) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.club_typical_reset)) },
                                onClick = { menuOpen = false; onReset() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.club_delete), color = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; onDelete() },
                        )
                    }
                }
            }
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

    /** The other ways the player swings the club, each with the distance they aim for. A shot with none of them is a full swing. */
    @Composable
    private fun Swings(club: Club, onAdd: () -> Unit) {
        SectionTitle(stringResource(R.string.club_swings_title))
        WhiteCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.club_swings_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                club.swings.forEach { swing ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.removeSwing(swing.id) }) {
                            Icon(Icons.Default.Close, stringResource(R.string.club_swing_remove, swing.name), tint = MaterialTheme.colorScheme.error)
                        }
                        Text(swing.name, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        FilledTonalIconButton(onClick = { viewModel.adjustSwingCarry(swing.id, -CARRY_STEP_YARDS) }) { Text("−", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                        Text(stringResource(R.string.yards_value, swing.carryYards), Modifier.padding(horizontal = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        FilledTonalIconButton(onClick = { viewModel.adjustSwingCarry(swing.id, CARRY_STEP_YARDS) }) { Icon(Icons.Default.Add, stringResource(R.string.club_typical_more)) }
                    }
                }
                FilledTonalButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.club_swing_add), fontWeight = FontWeight.Bold) }
            }
        }
    }

    /** Asks for the name of a new swing and how far the player aims to hit it. It starts at three quarters of the club's distance. */
    @Composable
    private fun AddSwingDialog(club: Club, onDismiss: () -> Unit, onAdd: (String, Int) -> Unit) {
        var name by remember { mutableStateOf("") }
        var yards by remember { mutableStateOf((club.typicalCarryYards * 3 / 4 / CARRY_STEP_YARDS * CARRY_STEP_YARDS).toString()) }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.club_swing_add_title, club.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.club_swing_name)) }, singleLine = true)
                    OutlinedTextField(
                        yards, { text -> yards = text.filter { it.isDigit() }.take(3) },
                        label = { Text(stringResource(R.string.club_swing_yards)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && yards.isNotEmpty(), onClick = { onAdd(name, yards.toInt()) }) { Text(stringResource(R.string.club_swing_add_confirm)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Statistics(club: Club, report: ClubReport?, filter: SwingFilter, rateHits: Boolean) {
        SectionTitle(stringResource(R.string.club_statistics))
        // A club with swings can be looked at all together, or one way of swinging at a time.
        if (club.swings.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(filter == SwingFilter.All, { viewModel.onSwingFilterChanged(SwingFilter.All) }, { Text(stringResource(R.string.club_swing_all)) })
                FilterChip(filter == SwingFilter.Full, { viewModel.onSwingFilterChanged(SwingFilter.Full) }, { Text(stringResource(R.string.club_swing_full)) })
                club.swings.forEach { swing ->
                    FilterChip(filter == SwingFilter.Only(swing.id), { viewModel.onSwingFilterChanged(SwingFilter.Only(swing.id)) }, { Text(swing.name) })
                }
            }
        }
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
