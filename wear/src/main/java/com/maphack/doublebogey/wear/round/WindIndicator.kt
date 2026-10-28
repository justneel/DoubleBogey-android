package com.maphack.doublebogey.wear.round

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import com.maphack.doublebogey.holemap.WindArrow
import com.maphack.doublebogey.shared.weather.WindKind
import com.maphack.doublebogey.wear.R

/** How far the wind sits from the right edge of the round screen, which curves away at the middle less than anywhere else. */
internal val WIND_EDGE_PADDING: Dp = 6.dp

/** The wind on the right edge: an arrow for the way it blows (the pin is up) over its speed. Calm is the word alone. */
@Composable
internal fun WindIndicator(speed: String, kind: WindKind?, towardDegrees: Float, modifier: Modifier = Modifier) {
    Column(
        modifier.background(Color(0xB30B1A12), RoundedCornerShape(12.dp)).padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        if (kind == WindKind.Calm) {
            Text(stringResource(R.string.wind_calm), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6ECE6))
        } else {
            WindArrow(towardDegrees, Color(0xFFE6ECE6), size = 16.dp)
            // "12 mph" is one line, so the unit goes under the number to keep the box narrow.
            Text(speed.substringBefore(' '), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6ECE6))
            Text(speed.substringAfter(' ', ""), fontSize = 8.sp, color = Color(0xFFB7C4BA))
        }
    }
}
