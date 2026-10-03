package com.justneel.golfrangefinder.wear.round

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.wear.R
import com.justneel.golfrangefinder.wear.ui.theme.GolfColors

private const val MAX_PUTTS = 9

/** On the green: shows the strokes so far and asks how many putts the player took. */
@Composable
fun GreenUI(
    holeRef: Int,
    shots: Int,
    suggestedPutts: Int,
    onSave: (putts: Int) -> Unit,
) {
    var putts by remember(holeRef) { mutableIntStateOf(suggestedPutts) }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.hole_number, holeRef) + " · " + stringResource(R.string.on_the_green), style = MaterialTheme.typography.labelMedium)
        Text(pluralStringResource(R.plurals.strokes_so_far, shots, shots), style = MaterialTheme.typography.labelSmall, color = GolfColors.Muted)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.putts), style = MaterialTheme.typography.labelSmall, color = GolfColors.Muted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = { putts = (putts - 1).coerceAtLeast(0) }, modifier = Modifier.size(40.dp)) {
                Text("−", fontSize = 20.sp)
            }
            Text("$putts", Modifier.width(44.dp), fontSize = 40.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            FilledTonalButton(onClick = { putts = (putts + 1).coerceAtMost(MAX_PUTTS) }, modifier = Modifier.size(40.dp)) {
                Text("+", fontSize = 20.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Button(onClick = { onSave(putts) }, colors = ButtonDefaults.buttonColors()) {
            Text(stringResource(R.string.save_total, shots + putts))
        }
    }
}
