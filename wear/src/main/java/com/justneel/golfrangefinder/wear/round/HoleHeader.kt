package com.justneel.golfrangefinder.wear.round

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.CurvedLayout
import androidx.wear.compose.foundation.CurvedModifier
import androidx.wear.compose.foundation.CurvedTextStyle
import androidx.wear.compose.foundation.weight
import androidx.wear.compose.foundation.basicCurvedText
import androidx.wear.compose.foundation.curvedBox
import androidx.wear.compose.foundation.curvedRow
import androidx.wear.compose.foundation.size
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.wear.R
import kotlinx.coroutines.delay
import java.util.Date

/**
 * One line along the top edge: the hole on the left, the time in the middle, and the par on the right, all following the
 * curve of the screen.
 */
@Composable
fun CurvedHoleHeader(holeRef: Int, par: Int) {
    val time = currentTimeText()
    val style = CurvedTextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6ECE6))
    val hole = stringResource(R.string.hole_number, holeRef)
    val parText = stringResource(R.string.par_number, par)
    CurvedLayout(Modifier.fillMaxSize()) {
        curvedRow(CurvedModifier.size(sweepDegrees = HEADER_SWEEP_DEGREES, thickness = HEADER_THICKNESS)) {
            basicCurvedText(hole, style = style)
            curvedBox(CurvedModifier.weight(1f)) {}
            basicCurvedText(time, style = style)
            curvedBox(CurvedModifier.weight(1f)) {}
            basicCurvedText(parText, style = style)
        }
    }
}

/** How much of the top edge the header spreads over, in degrees, and how tall it is. */
private const val HEADER_SWEEP_DEGREES = 120f
private val HEADER_THICKNESS = 22.dp

/** The time of day as the watch shows it (12 or 24 hour), kept current to the minute. */
@Composable
private fun currentTimeText(): String {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000L - now % 60_000L)
        }
    }
    return remember(now) { DateFormat.getTimeFormat(context).format(Date(now)) }
}

/** A small pill on the left of the map: which shot this is, and how far the last one went. */
@Composable
fun ShotPill(strokeNumber: Int, lastShotYards: Int?, modifier: Modifier = Modifier) {
    Column(
        modifier.background(Color(0xCC0B1A12), RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(stringResource(R.string.shot_number, strokeNumber), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6ECE6))
        if (lastShotYards != null) {
            Text(stringResource(R.string.last_shot_yards, lastShotYards), fontSize = 10.sp, color = GolfColors.Muted)
        }
    }
}
