package com.maphack.doublebogey.wear.update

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
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.maphack.doublebogey.holemap.GolfColors
import com.maphack.doublebogey.wear.R

/** What the screen needs: the server's own words, or empty for the app's. */
data class UpdateRequiredViewState(val message: String = "")

/**
 * Shown instead of the app when the server says this version of the watch app is too old (`minWatchVersionCode`). The watch can't
 * open a store page for itself, so it says what to do.
 */
class UpdateRequiredUI {
    @Composable
    fun Content(state: UpdateRequiredViewState) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(R.string.update_required_title), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                state.message.ifBlank { stringResource(R.string.update_required_message) },
                style = MaterialTheme.typography.labelSmall, color = GolfColors.Muted, textAlign = TextAlign.Center,
            )
        }
    }
}
