package com.justneel.golfrangefinder.wear.round

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.shared.geo.DistanceUnit
import com.justneel.golfrangefinder.wear.R

/**
 * A short list of what the player needs to know, on the left of the map: the hole, its par, how far the pin is (before the first shot, the yardage on the scorecard when there is one), and, after the
 * first shot, which shot this is and how far the last one went. When a button shows at the bottom of the map, the list is [compact] and the
 * player's distance to the pin, which the map shows too, is left off, so the list doesn't run down behind the button. The map is drawn to the right of it ([com.justneel.golfrangefinder.shared.scene.SceneFrame.Watch]).
 */
@Composable
fun HoleInfoList(holeRef: Int, par: Int?, yardsToPin: Int? = null, cardYards: Int? = null, strokeNumber: Int? = null, lastShotYards: Int? = null, penaltyStrokes: Int = 0, compact: Boolean = false, unit: DistanceUnit = DistanceUnit.Yards, modifier: Modifier = Modifier) {
    val bright = Color(0xFFE6ECE6)
    Column(modifier.background(Color(0xB30B1A12), RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text(stringResource(R.string.hole_number, holeRef), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = bright)
        if (par != null) Text(stringResource(R.string.par_number, par), fontSize = 11.sp, color = GolfColors.Muted)
        // Compact leaves the distance to the pin out, to keep the list short when a button sits under it.
        if (compact) {
            // Nothing here.
        } else if (cardYards != null) {
            // At the tee, before the first shot, the hole's length from the scorecard.
            Text(stringResource(R.string.yards_value, unit.format(cardYards)), Modifier.padding(top = 5.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = bright)
        } else if (yardsToPin != null) {
            Text(stringResource(R.string.yards_value, unit.format(yardsToPin)), Modifier.padding(top = 5.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = bright)
            Text(stringResource(R.string.to_pin), fontSize = 10.sp, color = GolfColors.Muted)
        }
        if (strokeNumber != null) {
            Text(stringResource(R.string.shot_number, strokeNumber), Modifier.padding(top = 5.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = bright)
            if (lastShotYards != null) {
                Text(stringResource(R.string.last_shot_yards, unit.format(lastShotYards)), fontSize = 10.sp, color = GolfColors.Muted)
            }
        }
        // Penalty strokes added on the hole, so the player sees they're counted.
        if (penaltyStrokes > 0) {
            Text(stringResource(R.string.penalty_on_map, penaltyStrokes), Modifier.padding(top = 5.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GolfColors.Accent)
        }
    }
}
