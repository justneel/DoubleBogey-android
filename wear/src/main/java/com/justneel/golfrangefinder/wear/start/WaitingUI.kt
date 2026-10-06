package com.justneel.golfrangefinder.wear.start

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.wear.R

/**
 * The first screen. The phone starts every round, so this tells the player to start one there. When the round
 * arrives, the app opens its round screen on its own.
 */
class WaitingUI(
    /** Opens the debug log. Null in release builds. */
    private val onOpenDebugLog: (() -> Unit)? = null,
) {
    @Composable
    fun Content() {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(R.string.start_on_phone_title), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.start_on_phone_hint),
                style = MaterialTheme.typography.labelSmall, color = GolfColors.Muted, textAlign = TextAlign.Center,
            )
            onOpenDebugLog?.let {
                Spacer(Modifier.height(8.dp))
                CompactButton(onClick = it) { Text("Debug log") }
            }
        }
    }
}
