package com.justneel.golfrangefinder.phone.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.justneel.golfrangefinder.phone.R

/** Asks whether to keep the round that's ending. Saving adds it to the round history, and discarding drops it. */
@Composable
fun EndRoundDialog(onSave: () -> Unit, onDiscard: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.end_round_question)) },
        text = { Text(stringResource(R.string.end_round_message)) },
        confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.save_round)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onDiscard) { Text(stringResource(R.string.discard_round)) }
                TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
