package com.justneel.golfrangefinder.phone.bag

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.R

private const val CARRY_STEP_YARDS = 5

/** Choose which clubs are in the bag and how far each one goes. The watch offers these clubs after each shot. */
@OptIn(ExperimentalMaterial3Api::class)
class BagUI(private val viewModel: BagViewModel) {

    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: BagViewState) {
        Scaffold(
            topBar = {
                TopAppBar(title = { Text(pluralStringResource(R.plurals.my_bag, state.clubCount, state.clubCount)) })
            },
        ) { padding ->
            LazyColumn(Modifier.padding(padding)) {
                items(state.items, key = { it.club.id }) { item ->
                    ListItem(
                        headlineContent = { Text(item.club.name) },
                        supportingContent = {
                            if (item.inBag) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { viewModel.adjustCarry(item.club.id, -CARRY_STEP_YARDS) }) { Text("−$CARRY_STEP_YARDS") }
                                    Text(stringResource(R.string.typical_carry, item.club.typicalCarryYards), Modifier.padding(horizontal = 4.dp))
                                    TextButton(onClick = { viewModel.adjustCarry(item.club.id, CARRY_STEP_YARDS) }) { Text("+$CARRY_STEP_YARDS") }
                                }
                            }
                        },
                        trailingContent = {
                            Switch(checked = item.inBag, onCheckedChange = { viewModel.setInBag(item.club.id, it) })
                        },
                    )
                }
            }
        }
    }
}
