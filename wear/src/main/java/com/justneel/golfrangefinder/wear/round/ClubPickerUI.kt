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

/** Step one of confirming a shot. The crown scrolls the bag, and the suggested club is preselected. */
@Composable
fun ClubPickerUI(
    confirm: ConfirmState,
    onClubSelected: (String) -> Unit,
    onNotAShot: () -> Unit,
) {
    // Without this, back leaves the app. Backing out is the same as saying the swing wasn't a shot.
    BackHandler(onBack = onNotAShot)
    val listState = rememberTransformingLazyColumnState()
    val title = stringResource(R.string.which_club)
    LaunchedEffect(confirm.suggestedClubId) {
        val index = confirm.clubs.indexOfFirst { it.id == confirm.suggestedClubId }
        if (index >= 0) listState.scrollToItem(index)
    }
    Box(Modifier.fillMaxSize()) {
    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            // The title curves along the top edge, so the list starts below it.
            contentPadding = PaddingValues(
                start = SIDE_PADDING,
                end = SIDE_PADDING,
                top = contentPadding.calculateTopPadding() + TITLE_HEIGHT,
                bottom = contentPadding.calculateBottomPadding(),
            ),
        ) {
            items(confirm.clubs.size) { i ->
                val club = confirm.clubs[i]
                val suggested = club.id == confirm.suggestedClubId
                Button(
                    onClick = { onClubSelected(club.id) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (suggested) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                ) {
                    Text(club.name, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
            }
            item {
                Button(
                    onClick = onNotAShot,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                ) {
                    Text(stringResource(R.string.not_a_shot), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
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

private val TITLE_HEIGHT = 30.dp

/** Space between the buttons and the edge of the screen. */
private val SIDE_PADDING = 26.dp
