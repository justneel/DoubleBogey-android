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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.wear.R

private const val MAX_PUTTS = 9
private const val MAX_SHOTS = 30

/**
 * A hole's score as two counters, the shots to the green and the putts, with a button that saves them. It's the screen on
 * the green, and the screen for fixing an earlier hole. [key] says which hole the counters are for, so they start over
 * for another one.
 */
@Composable
fun ScoreCountersUI(
    key: Any,
    title: String,
    initialShots: Int,
    initialPutts: Int,
    onSave: (shots: Int, putts: Int) -> Unit,
) {
    var shots by remember(key) { mutableIntStateOf(initialShots) }
    var putts by remember(key) { mutableIntStateOf(initialPutts) }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(2.dp))
        Counter(stringResource(R.string.shots), shots, { shots = (shots - 1).coerceAtLeast(0) }, { shots = (shots + 1).coerceAtMost(MAX_SHOTS) })
        Counter(stringResource(R.string.putts), putts, { putts = (putts - 1).coerceAtLeast(0) }, { putts = (putts + 1).coerceAtMost(MAX_PUTTS) })
        Spacer(Modifier.height(4.dp))
        Button(onClick = { onSave(shots, putts) }, colors = ButtonDefaults.buttonColors()) {
            Text(stringResource(R.string.save_total, shots + putts))
        }
    }
}

@Composable
private fun Counter(label: String, value: Int, onLess: () -> Unit, onMore: () -> Unit) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = GolfColors.Muted)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = onLess, modifier = Modifier.size(34.dp)) { Text("−", fontSize = 18.sp) }
        Text("$value", Modifier.width(44.dp), fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        FilledTonalButton(onClick = onMore, modifier = Modifier.size(34.dp)) { Text("+", fontSize = 18.sp) }
    }
}
