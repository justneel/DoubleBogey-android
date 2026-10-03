package com.justneel.golfrangefinder.wear.start

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.wear.R
import com.justneel.golfrangefinder.wear.ui.theme.GolfColors

/** The first screen: pick the starting hole and begin the round. */
class StartUI(
    private val viewModel: StartViewModel,
    private val onStart: (courseId: Long, startingHole: Int) -> Unit,
    private val onResume: () -> Unit,
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            // Start either way. Without location the map waits for a GPS fix, and without notifications the ongoing-round shortcut is hidden.
            state.course?.let { onStart(it.osmId, state.startingHole) }
        }
        Content(state, onStartClick = { permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)) }, onResumeClick = onResume)
    }

    @Composable
    fun Content(state: StartViewState, onStartClick: () -> Unit, onResumeClick: () -> Unit = {}) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                state.course?.name ?: stringResource(if (state.loading) R.string.loading else R.string.course_not_found),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.starting_hole), style = MaterialTheme.typography.labelSmall, color = GolfColors.Muted)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = { viewModel.onStartingHoleChanged(-1) }, Modifier.size(38.dp), enabled = state.canStart) {
                    Text("−", fontSize = 18.sp)
                }
                Text("${state.startingHole}", Modifier.width(40.dp), fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                FilledTonalButton(onClick = { viewModel.onStartingHoleChanged(1) }, Modifier.size(38.dp), enabled = state.canStart) {
                    Text("+", fontSize = 18.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (state.canResume) {
                Button(onClick = onResumeClick) { Text(stringResource(R.string.resume_round)) }
            } else {
                Button(onClick = onStartClick, enabled = state.canStart) { Text(stringResource(R.string.start_round)) }
            }
        }
    }
}
