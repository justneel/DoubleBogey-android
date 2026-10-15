package com.justneel.golfrangefinder.phone.debug

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.Success

/**
 * Debug builds only: the **Screenshot the watch** row of Settings > Debug builds, and the dialog that follows. The dialog shows the
 * watch's screen and a box for what is wrong with it. The report and the note stay on the phone for the computer to pull. Release
 * builds have an empty version of this row.
 */
@Composable
fun WatchReportRow() {
    // A preview has no Hilt to make the view model, and nothing to ask the watch.
    if (LocalInspectionMode.current) {
        WatchReportRowContent(WatchReportViewState(), WatchReportActions())
        return
    }
    val viewModel: WatchReportViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    WatchReportRowContent(
        state,
        WatchReportActions(
            onTake = viewModel::onTakeScreenshot,
            onNoteChanged = viewModel::onNoteChanged,
            onSave = viewModel::onSave,
            onDiscard = viewModel::onDiscard,
            onClose = viewModel::onClose,
        ),
    )
}

/** The same report from a button on the Home screen, below the round in progress. */
@Composable
fun WatchReportButton() {
    if (LocalInspectionMode.current) {
        WatchReportButtonContent(WatchReportViewState(), WatchReportActions())
        return
    }
    val viewModel: WatchReportViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    WatchReportButtonContent(
        state,
        WatchReportActions(
            onTake = viewModel::onTakeScreenshot,
            onNoteChanged = viewModel::onNoteChanged,
            onSave = viewModel::onSave,
            onDiscard = viewModel::onDiscard,
            onClose = viewModel::onClose,
        ),
    )
}

@Composable
private fun WatchReportButtonContent(state: WatchReportViewState, actions: WatchReportActions) {
    Button(
        onClick = actions.onTake,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onBackground, contentColor = MaterialTheme.colorScheme.background),
    ) { Text("Screenshot the watch (debug)", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    WatchReportDialogs(state, actions)
}

private class WatchReportActions(
    val onTake: () -> Unit = {},
    val onNoteChanged: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onClose: () -> Unit = {},
)

@Composable
private fun WatchReportRowContent(state: WatchReportViewState, actions: WatchReportActions) {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Screenshot the watch", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "Takes a picture of the watch's screen and saves everything the watch knows (round, GPS, compass, settings, bag, log), then asks what is wrong. " +
                    "Pull the reports to the computer with tools/pull_watch_reports.sh." +
                    if (state.waiting > 0) " ${state.waiting} saved on this phone." else "",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = actions.onTake) { Text("Take") }
    }
    WatchReportDialogs(state, actions)
}

@Composable
private fun WatchReportDialogs(state: WatchReportViewState, actions: WatchReportActions) {
    when (val report = state.report) {
        is Loading -> AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text("Asking the watch") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Text("The watch buzzes when it gets the request. Raise your wrist if its screen is off: the app has to be showing.")
                }
            },
        )
        is Fail -> AlertDialog(
            onDismissRequest = actions.onClose,
            confirmButton = { TextButton(onClick = actions.onTake) { Text("Try again") } },
            dismissButton = { TextButton(onClick = actions.onClose) { Text("Close") } },
            title = { Text("No report") },
            text = { Text(report.error.message ?: "The watch didn't send a report.") },
        )
        is Success -> {
            val shown = report()
            val screenshot = remember(shown.screenshot) { shown.screenshot?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap() }
            AlertDialog(
                // A report is kept or deleted on purpose, so a tap outside the dialog doesn't close it.
                onDismissRequest = {},
                confirmButton = { Button(onClick = actions.onSave) { Text("Save") } },
                dismissButton = { TextButton(onClick = actions.onDiscard) { Text("Discard") } },
                title = { Text("What is wrong?") },
                text = { WatchReportForm(screenshot, shown.problem, state.note, actions.onNoteChanged) },
            )
        }
        else -> Unit
    }
}

/** The watch's screen and the box for what is wrong with it. */
@Composable
fun WatchReportForm(screenshot: ImageBitmap?, problem: String?, note: String, onNoteChanged: (String) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (screenshot != null) {
            Image(bitmap = screenshot, contentDescription = "The watch's screen", modifier = Modifier.fillMaxWidth())
        } else {
            Text("No screenshot: ${problem ?: "the watch didn't send one"}. Everything else was saved.", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
        }
        OutlinedTextField(
            value = note,
            onValueChange = onNoteChanged,
            modifier = Modifier.fillMaxWidth().height(140.dp),
            label = { Text("Say what looks wrong, and what you expected") },
        )
    }
}
