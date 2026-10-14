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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.wear.R

private const val MAX_PUTTS = 9
private const val MAX_SHOTS = 30
private const val MAX_PENALTIES = 9

/**
 * A hole's score. The first page has the two counters nearly every hole needs, the shots to the green and the putts. Swiping to
 * the right shows a counter for the penalty strokes, which are rare. Both pages have the button that saves the hole, and it
 * says the total of the shots, putts and penalty strokes. It's the screen on the green, and the screen for fixing an earlier
 * hole. [key] says which hole the counters are for, so they start over for another one. The penalty strokes start at
 * [initialPenalties], the ones already added on the hole. [initialPage] is for previews.
 */
@Composable
fun ScoreCountersUI(
    key: Any,
    title: String,
    initialShots: Int,
    initialPutts: Int,
    initialPenalties: Int = 0,
    initialPage: Int = 0,
    onSave: (shots: Int, putts: Int, penalties: Int) -> Unit,
) {
    var shots by remember(key) { mutableIntStateOf(initialShots) }
    var putts by remember(key) { mutableIntStateOf(initialPutts) }
    var penalties by remember(key) { mutableIntStateOf(initialPenalties) }
    val pagerState = rememberPagerState(initialPage = initialPage) { 2 }
    val save = @Composable {
        Button(onClick = { onSave(shots, putts, penalties) }, colors = ButtonDefaults.buttonColors()) {
            Text(stringResource(R.string.save_total, shots + putts + penalties))
        }
    }
    HorizontalPagerScaffold(pagerState) {
        HorizontalPager(pagerState, Modifier.fillMaxSize()) { page ->
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (page == 0) {
                    Text(title, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(2.dp))
                    Counter(stringResource(R.string.shots), shots, { shots = (shots - 1).coerceAtLeast(0) }, { shots = (shots + 1).coerceAtMost(MAX_SHOTS) })
                    Counter(stringResource(R.string.putts), putts, { putts = (putts - 1).coerceAtLeast(0) }, { putts = (putts + 1).coerceAtMost(MAX_PUTTS) })
                } else {
                    Text(title, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(2.dp))
                    Counter(stringResource(R.string.penalty_strokes_title), penalties, { penalties = (penalties - 1).coerceAtLeast(0) }, { penalties = (penalties + 1).coerceAtMost(MAX_PENALTIES) })
                }
                Spacer(Modifier.height(4.dp))
                save()
            }
        }
    }
}

/**
 * Adds penalty strokes to the hole in play: a counter that starts at one, which the player raises or lowers, and a button that
 * adds that many.
 */
@Composable
fun PenaltyUI(onAdd: (count: Int) -> Unit) {
    var count by remember { mutableIntStateOf(1) }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.penalty_strokes_title), style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = { count = (count - 1).coerceAtLeast(1) }, modifier = Modifier.size(40.dp)) { Text("−", fontSize = 20.sp) }
            Text("$count", Modifier.width(52.dp), fontSize = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            FilledTonalButton(onClick = { count = (count + 1).coerceAtMost(MAX_PENALTIES) }, modifier = Modifier.size(40.dp)) { Text("+", fontSize = 20.sp) }
        }
        Spacer(Modifier.height(10.dp))
        Button(onClick = { onAdd(count) }, colors = ButtonDefaults.buttonColors()) {
            Text(pluralStringResource(R.plurals.add_penalty_strokes, count, count))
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
