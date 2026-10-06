package com.justneel.golfrangefinder.phone.bag

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.justneel.golfrangefinder.phone.ui.WhiteCard
import com.justneel.golfrangefinder.shared.club.ClubCatalog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.shared.club.Club
import com.justneel.golfrangefinder.shared.club.ClubCategory

/** The clubs in the bag. The + button adds one, from a group (woods, hybrids, irons, putter). Tapping a club opens its statistics. */
@OptIn(ExperimentalMaterial3Api::class)
class BagUI(
    private val viewModel: BagViewModel,
    private val onClubClick: (clubId: String) -> Unit,
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: BagViewState) {
        Scaffold { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.bag_title), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            pluralStringResource(R.plurals.bag_club_count, state.clubCount, state.clubCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(onClick = viewModel::onAddClicked) { Icon(Icons.Default.Add, stringResource(R.string.bag_add_club)) }
                }
                if (state.clubs.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.bag_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.clubs, key = { it.club.id }) { item -> ClubCard(item) }
                    }
                }
            }
        }
        state.picker?.let { Picker(it) }
    }

    /** One club: its short name in a circle, its name and type, and its distance. */
    @Composable
    private fun ClubCard(item: BagClub) {
        WhiteCard(Modifier.clickable { onClubClick(item.club.id) }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                ClubCircle(item.club.shortName)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(item.club.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(stringResource(kindName(item.club)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // The average of the player's shots, or the estimate until there are some. A putter has no distance to show.
                when {
                    item.club.id == PUTTER_ID -> Unit
                    item.averageYards != null -> Text(stringResource(R.string.yards_value, item.averageYards), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    else -> Text(stringResource(R.string.club_typical_yards, item.club.typicalCarryYards), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.padding(start = 4.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    @Composable
    private fun Picker(picker: ClubPicker) {
        // Back goes up one level before it closes the sheet.
        BackHandler(onBack = viewModel::onPickerBack)
        ModalBottomSheet(
            onDismissRequest = viewModel::onPickerDismissed,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            PickerContent(picker)
        }
    }

    /** What the sheet shows: the groups, or the clubs of one group. It's separate from the sheet so a preview can draw it. */
    @Composable
    fun PickerContent(picker: ClubPicker) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (picker.category == null) {
                Text(stringResource(R.string.bag_add_club), Modifier.padding(horizontal = 4.dp), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground)
                picker.categories.forEach { option -> CategoryCard(option) }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = viewModel::onPickerBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    Text(
                        stringResource(categoryName(picker.category)),
                        Modifier.padding(start = 12.dp),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                if (picker.clubs.isEmpty()) {
                    Text(stringResource(R.string.bag_category_all_added), Modifier.padding(4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                picker.clubs.forEach { club -> AddClubCard(club) }
            }
        }
    }

    @Composable
    private fun CategoryCard(option: CategoryOption) {
        val enabled = option.available > 0
        WhiteCard(Modifier.alpha(if (enabled) 1f else 0.5f).clickable(enabled = enabled) { viewModel.onCategoryChosen(option.category) }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                ClubCircle(categorySymbol(option.category))
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(stringResource(categoryName(option.category)), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        if (enabled) pluralStringResource(R.plurals.bag_category_available, option.available, option.available) else stringResource(R.string.bag_category_all_added),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (enabled) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    @Composable
    private fun AddClubCard(club: Club) {
        WhiteCard(Modifier.clickable { viewModel.onClubChosen(club.id) }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                ClubCircle(club.shortName)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(club.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(stringResource(kindName(club)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.Add, stringResource(R.string.bag_add_club), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }

    private fun categorySymbol(category: ClubCategory): String = when (category) {
        ClubCategory.Woods -> "W"
        ClubCategory.Hybrids -> "H"
        ClubCategory.Irons -> "i"
        ClubCategory.Putter -> "Pt"
    }

    private fun categoryName(category: ClubCategory): Int = when (category) {
        ClubCategory.Woods -> R.string.bag_category_woods
        ClubCategory.Hybrids -> R.string.bag_category_hybrids
        ClubCategory.Irons -> R.string.bag_category_irons
        ClubCategory.Putter -> R.string.bag_category_putter
    }

}
