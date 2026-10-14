package com.justneel.golfrangefinder.wear.round

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.material3.AlertDialogContent
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Text

/**
 * The last step of confirming a shot when the phone's Settings turn rating off: a confirmation dialog with the club, and the swing
 * if it has one, and an X and a check mark side by side. The check saves the shot as a good hit. The X, or a back swipe, goes back
 * to choosing the club. It's there so a mis-hit isn't saved by a stray tap on a club.
 */
@Composable
fun ConfirmShotUI(
    confirm: ConfirmState,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    // Back is the same as the X. The dialog's own content is drawn in place, so the screen is the dialog and nothing sits behind it.
    BackHandler(onBack = onBack)
    AlertDialogContent(
        title = { Text(confirm.selectedClub?.name.orEmpty(), textAlign = TextAlign.Center) },
        // A swing other than a full one is named under the club.
        text = confirm.selectedSwing?.let { swing -> { Text(swing.name, textAlign = TextAlign.Center) } },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = onSave) },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = onBack) },
    )
}
