package com.justneel.golfrangefinder.wear.round

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.CurvedLayout
import androidx.wear.compose.foundation.CurvedTextStyle
import androidx.wear.compose.foundation.basicCurvedText
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.wear.R

/**
 * Step two of confirming a shot with a club that has swings: how it was swung. The full swing comes first, then the club's
 * swings, each with the distance the player aims for. The swing the app suggests for the distance is highlighted. Back goes to the clubs.
 */
@Composable
fun SwingPickerUI(
    confirm: ConfirmState,
    onSwingSelected: (String?) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val club = confirm.selectedClub ?: return
    val listState = rememberTransformingLazyColumnState()
    val title = stringResource(R.string.which_swing)
    // The suggestion only counts for the club it was made for.
    val suggestedId = confirm.suggestedSwingId.takeIf { club.id == confirm.suggestedClubId }
    val suggestsFull = club.id == confirm.suggestedClubId && confirm.suggestedSwingId == null
    // The list has the full swing first, then the club's swings. The suggested one starts in view.
    LaunchedEffect(club.id, suggestedId) {
        val index = club.swings.indexOfFirst { it.id == suggestedId } + 1
        if (index > 0) listState.scrollToItem(index)
    }
    Box(Modifier.fillMaxSize()) {
        ScreenScaffold(scrollState = listState) { contentPadding ->
            TransformingLazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = SIDE_PADDING,
                    end = SIDE_PADDING,
                    top = contentPadding.calculateTopPadding() + TITLE_HEIGHT,
                    bottom = contentPadding.calculateBottomPadding(),
                ),
            ) {
                item {
                    SwingButton(stringResource(R.string.full_swing), confirm.unit.format(club.carryYards), highlighted = suggestsFull) { onSwingSelected(null) }
                }
                items(club.swings.size) { i ->
                    val swing = club.swings[i]
                    SwingButton(swing.name, confirm.unit.format(swing.carryYards), highlighted = swing.id == suggestedId) { onSwingSelected(swing.id) }
                }
            }
        }
        CurvedLayout(Modifier.fillMaxSize()) {
            basicCurvedText(
                title,
                style = CurvedTextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6ECE6)),
            )
        }
    }
}

@Composable
private fun SwingButton(name: String, distance: String, highlighted: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = if (highlighted) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
        label = { Text(name, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        secondaryLabel = { Text(distance, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
    )
}

private val TITLE_HEIGHT = 30.dp

/** Space between the buttons and the edge of the screen. */
private val SIDE_PADDING = 26.dp
