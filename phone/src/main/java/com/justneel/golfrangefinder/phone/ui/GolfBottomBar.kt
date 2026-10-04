package com.justneel.golfrangefinder.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justneel.golfrangefinder.phone.R

/** The four places the bottom bar goes to. Play, in the middle, isn't one of them: it starts or resumes a round. */
enum class BottomTab { Home, Stats, Bag, Settings }

/** The bottom bar: Home and Stats, a raised Play button in the middle, then Bag and Settings. */
@Composable
fun GolfBottomBar(selected: BottomTab?, onTab: (BottomTab) -> Unit, onPlay: () -> Unit, modifier: Modifier = Modifier, roundInProgress: Boolean = false) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).windowInsetsPadding(WindowInsets.navigationBars)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().height(62.dp), verticalAlignment = Alignment.CenterVertically) {
            Tab(BottomTab.Home, selected, onTab, stringResource(R.string.home)) { TabIcon(Icons.Default.Home, it) }
            Tab(BottomTab.Stats, selected, onTab, stringResource(R.string.stats)) { BarsIcon(it) }
            PlayButton(onPlay, roundInProgress, Modifier.weight(1f))
            Tab(BottomTab.Bag, selected, onTab, stringResource(R.string.bag)) { TabIcon(Icons.Default.Build, it) }
            Tab(BottomTab.Settings, selected, onTab, stringResource(R.string.settings)) { TabIcon(Icons.Default.Settings, it) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(
    tab: BottomTab,
    selected: BottomTab?,
    onTab: (BottomTab) -> Unit,
    label: String,
    icon: @Composable (Color) -> Unit,
) {
    val color = if (tab == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.weight(1f).height(62.dp).clickable { onTab(tab) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        icon(color)
        Text(label, color = color, fontSize = 11.sp, fontWeight = if (tab == selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun TabIcon(icon: ImageVector, tint: Color) = Icon(icon, null, Modifier.size(24.dp), tint = tint)

/** Three bars of different heights. */
@Composable
private fun BarsIcon(tint: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width / 7f
        listOf(0.45f, 0.75f, 0.6f).forEachIndexed { i, h ->
            drawRoundRect(
                tint, Offset(w * (1.2f + i * 2f), size.height * (0.9f - h * 0.75f)), Size(w * 1.4f, size.height * h * 0.75f),
                androidx.compose.ui.geometry.CornerRadius(w * 0.5f),
            )
        }
    }
}

/** The raised button in the middle of the bar, with a golf flag on it. It says Resume while a round is under way. */
@Composable
private fun PlayButton(onClick: () -> Unit, roundInProgress: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.height(62.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = (-22).dp).size(58.dp).shadow(8.dp, CircleShape)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) { FlagIcon(Color.White) }
        Text(
            stringResource(if (roundInProgress) R.string.resume else R.string.play),
            Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun FlagIcon(tint: Color, modifier: Modifier = Modifier.size(26.dp)) {
    Canvas(modifier) {
        val stroke = size.width * 0.09f
        drawLine(tint, Offset(size.width * 0.3f, size.height * 0.12f), Offset(size.width * 0.3f, size.height * 0.88f), stroke, StrokeCap.Round)
        val pennant = Path().apply {
            moveTo(size.width * 0.3f, size.height * 0.14f)
            lineTo(size.width * 0.82f, size.height * 0.31f)
            lineTo(size.width * 0.3f, size.height * 0.5f)
            close()
        }
        drawPath(pennant, tint)
        drawLine(tint, Offset(size.width * 0.14f, size.height * 0.88f), Offset(size.width * 0.5f, size.height * 0.88f), stroke, StrokeCap.Round)
    }
}
