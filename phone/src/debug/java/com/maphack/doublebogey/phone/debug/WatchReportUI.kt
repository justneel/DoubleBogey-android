package com.maphack.doublebogey.phone.debug

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import com.maphack.doublebogey.phone.Loading

/**
 * Debug builds only: the **Screenshot the watch** row of Settings > Debug builds, and the dialog that follows. The dialog shows the
 * watch's screen (a shimmer until it arrives) and a box for what is wrong with it. The report and the note stay on the phone for the computer to pull. Release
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
    if (!state.open) return
    when {
        state.error != null -> AlertDialog(
            onDismissRequest = actions.onClose,
            confirmButton = { TextButton(onClick = actions.onTake) { Text("Try again") } },
            dismissButton = { TextButton(onClick = actions.onClose) { Text("Close") } },
            title = { Text("No report") },
            text = { Text(state.error) },
        )
        state.processing -> AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text("Processing") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Text("Your note is saved. Getting the rest of the logs from the watch.")
                }
            },
        )
        else -> {
            val shown = state.screenshot()
            val bitmap = remember(shown?.file) { shown?.file?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap() }
            val picture = when {
                state.screenshot is Loading<*> -> WatchReportPicture.Waiting
                bitmap != null -> WatchReportPicture.Shown(bitmap)
                else -> WatchReportPicture.Missing(shown?.problem)
            }
            AlertDialog(
                // A report is kept or deleted on purpose, so a tap outside the dialog doesn't close it.
                onDismissRequest = {},
                confirmButton = { Button(onClick = actions.onSave) { Text("Save") } },
                dismissButton = { TextButton(onClick = actions.onDiscard) { Text("Discard") } },
                title = { Text("What is wrong?") },
                text = { WatchReportForm(picture, state.note, actions.onNoteChanged) },
            )
        }
    }
}

/** What the form shows for the watch's screen. */
sealed interface WatchReportPicture {
    /** The watch hasn't sent it yet: a shimmering placeholder in its place. */
    data object Waiting : WatchReportPicture

    data class Shown(val bitmap: ImageBitmap) : WatchReportPicture

    /** There is none, and [problem] says why when the watch did. */
    data class Missing(val problem: String?) : WatchReportPicture
}

/** The watch's screen and the box for what is wrong with it. */
@Composable
fun WatchReportForm(picture: WatchReportPicture, note: String, onNoteChanged: (String) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (picture) {
            WatchReportPicture.Waiting -> ShimmerBox(Modifier.fillMaxWidth().aspectRatio(1f))
            is WatchReportPicture.Shown -> Image(bitmap = picture.bitmap, contentDescription = "The watch's screen", modifier = Modifier.fillMaxWidth())
            is WatchReportPicture.Missing -> Text(
                "No screenshot: ${picture.problem ?: "the watch didn't send one"}. Everything else is still saved.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.error,
            )
        }
        OutlinedTextField(
            value = note,
            onValueChange = onNoteChanged,
            modifier = Modifier.fillMaxWidth().height(140.dp),
            label = { Text("Say what looks wrong, and what you expected") },
        )
    }
}

/** A grey block with a light band that sweeps across it, for something that is still on its way. */
@Composable
private fun ShimmerBox(modifier: Modifier) {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.surface
    val sweep by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1_400, easing = LinearEasing)),
        label = "sweep",
    )
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .drawBehind {
                val x = size.width * sweep
                drawRect(
                    Brush.linearGradient(
                        colors = listOf(base, highlight, base),
                        start = Offset(x - size.width * 0.4f, 0f),
                        end = Offset(x + size.width * 0.4f, size.height * 0.4f),
                    ),
                )
            },
    )
}
