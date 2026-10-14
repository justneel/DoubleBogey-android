package com.justneel.golfrangefinder.phone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colors for scores against par. */
object ScoreColors {
    val Birdie = Color(0xFF2F7BD6)
    val Eagle = Color(0xFFF2B705)
    val EagleText = Color(0xFF9C7400)
    val Par = Color(0xFF2F7D3A)
}

/**
 * A hole's strokes, marked to celebrate good holes: a circle under par (two for an eagle) and a green square for par.
 * A score over par is plain text, so a bad hole isn't pointed out. A dash stands for a hole not scored yet.
 */
@Composable
fun ScoreMark(strokes: Int?, par: Int?, modifier: Modifier = Modifier) {
    if (strokes == null) {
        Box(modifier.size(MARK_SIZE), contentAlignment = Alignment.Center) {
            Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
        }
        return
    }
    val over = par?.let { strokes - it } ?: 0
    if (over >= 1) {
        Box(modifier.size(MARK_SIZE), contentAlignment = Alignment.Center) {
            Text("$strokes", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        return
    }
    val text = when {
        over <= -2 -> ScoreColors.EagleText
        over == -1 -> ScoreColors.Birdie
        else -> Color.White
    }
    val shapeModifier = when {
        over <= -2 -> Modifier.border(1.6.dp, ScoreColors.Eagle, CircleShape).padding(3.dp).border(1.6.dp, ScoreColors.Eagle, CircleShape)
        over == -1 -> Modifier.border(1.8.dp, ScoreColors.Birdie, CircleShape)
        else -> Modifier.background(ScoreColors.Par, RoundedCornerShape(4.dp))
    }
    Box(modifier.size(MARK_SIZE).then(shapeModifier), contentAlignment = Alignment.Center) {
        Text("$strokes", color = text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

private val MARK_SIZE = 30.dp
