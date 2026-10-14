package com.justneel.golfrangefinder.phone.summary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.ui.ScoreMark
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val HeroTop = Color(0xFF123222)
private val HeroBottom = Color(0xFF0A1A10)

/** What you shot, shown when a round ends: the score, the holes, and the clubs you used. */
class RoundSummaryUI(
    private val viewModel: RoundSummaryViewModel,
    private val onDone: () -> Unit,
    private val onReplay: (roundId: String) -> Unit = {},
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: RoundSummaryViewState) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.notFound -> Text(stringResource(R.string.round_not_found), Modifier.align(Alignment.Center))
                else -> Summary(state)
            }
        }
    }

    @Composable
    private fun Summary(state: RoundSummaryViewState) {
        val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Hero(state)
            Column(Modifier.padding(horizontal = 18.dp).padding(top = 16.dp, bottom = 100.dp + navigationBar), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HoleMarks(state.holes)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat(stringResource(R.string.putts_label), "${state.putts}", stringResource(R.string.putts_per_hole, "%.1f".format(Locale.US, state.puttsPerHole)), Modifier.weight(1f))
                    state.longest?.let {
                        Stat(stringResource(R.string.longest_shot), stringResource(R.string.avg_yards, it.yards), stringResource(R.string.longest_detail, it.clubName, it.holeRef), Modifier.weight(1f))
                    }
                }
                state.exercise?.let { Activity(it) }
                if (state.clubs.isNotEmpty()) Clubs(state.clubs)
                OutlinedButton(onClick = { onReplay(state.roundId) }, Modifier.fillMaxWidth().height(50.dp)) {
                    Text(stringResource(R.string.replay_round), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(100.dp + navigationBar)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))),
            )
            Button(
                onClick = onDone,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = navigationBar + 16.dp).height(54.dp),
            ) { Text(stringResource(R.string.done), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }

    @Composable
    private fun Hero(state: RoundSummaryViewState) {
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(HeroTop, HeroBottom))).padding(top = statusBar + 28.dp, bottom = 52.dp, start = 18.dp, end = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.round_complete).uppercase(), color = Color(0xFF9FD3A6), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("${state.strokes}", color = Color.White, fontSize = 92.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-3).sp, lineHeight = 96.sp)
            val holes = pluralStringResource(R.plurals.holes_played, state.holes.size, state.holes.size)
            val toPar = state.scoreToPar
            Text(
                if (toPar == null) holes else stringResource(R.string.over_under_and_holes, parText(toPar), holes),
                color = when {
                    toPar != null && toPar < 0 -> Color(0xFFA9E6B0)
                    else -> Color.White
                },
                fontSize = 18.sp, fontWeight = FontWeight.Bold,
            )
            if (state.parsOrBetter > 0) {
                Text(
                    pluralStringResource(R.plurals.pars_or_better, state.parsOrBetter, state.parsOrBetter),
                    color = Color(0xFFA9E6B0), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp),
                )
            }
            Text(
                listOfNotNull(
                    state.courseName,
                    SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date(state.startedAtMs)),
                    state.durationMinutes?.let { durationText(it) },
                ).joinToString(" · "),
                color = Color(0xFFBCD3C0), fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    @Composable
    private fun HoleMarks(holes: List<SummaryHole>) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.pullUp(HERO_OVERLAP)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Nine holes to a row, so an 18-hole round reads as the front nine and the back nine.
                holes.chunked(HOLES_PER_ROW).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { hole ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${hole.holeRef}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                ScoreMark(hole.strokes, hole.par)
                            }
                        }
                        repeat(HOLES_PER_ROW - row.size) { Box(Modifier.width(30.dp)) }
                    }
                }
            }
        }
    }

    @Composable
    private fun Stat(label: String, value: String, detail: String, modifier: Modifier) {
        Surface(modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(16.dp)) {
                Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                Text(value, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    /** What the watch measured: steps, distance, calories and heart rate, two to a row. Each is left out when it wasn't measured. */
    @Composable
    private fun Activity(exercise: ExerciseSummary) {
        val tiles = buildList<@Composable (Modifier) -> Unit> {
            exercise.steps?.takeIf { it > 0 }?.let { steps ->
                add { Stat(stringResource(R.string.steps_label), NumberFormat.getIntegerInstance().format(steps), stringResource(R.string.steps_detail), it) }
            }
            exercise.distanceMiles?.takeIf { it > 0.0 }?.let { miles ->
                add { Stat(stringResource(R.string.distance_label), stringResource(R.string.distance_miles, "%.1f".format(Locale.US, miles)), stringResource(R.string.distance_detail), it) }
            }
            exercise.caloriesKcal?.takeIf { it > 0.0 }?.let { kcal ->
                add { Stat(stringResource(R.string.calories_label), "${kcal.roundToInt()}", stringResource(R.string.calories_detail), it) }
            }
            exercise.averageBpm?.let { average ->
                add { Stat(stringResource(R.string.heart_rate_label), stringResource(R.string.heart_rate_bpm, average), exercise.maxBpm?.let { max -> stringResource(R.string.heart_rate_max, max) } ?: "", it) }
            }
        }
        if (tiles.isEmpty()) return
        Text(stringResource(R.string.your_activity), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, start = 2.dp))
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile -> tile(Modifier.weight(1f)) }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }

    @Composable
    private fun Clubs(clubs: List<ClubUse>) {
        Text(stringResource(R.string.your_clubs), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, start = 2.dp))
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column {
                clubs.forEachIndexed { index, club ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(club.clubName, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Text(
                            if (club.shots == 1) stringResource(R.string.club_one_shot) else stringResource(R.string.club_shots, club.shots),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            club.averageYards?.let { stringResource(R.string.avg_yards, it) } ?: "–",
                            Modifier.width(76.dp), textAlign = TextAlign.End, fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun parText(toPar: Int): String = when {
        toPar > 0 -> "+$toPar"
        toPar < 0 -> "$toPar"
        else -> stringResource(R.string.even_par)
    }

    @Composable
    private fun durationText(minutes: Int): String =
        if (minutes >= 60) stringResource(R.string.duration_hours_minutes, minutes / 60, minutes % 60) else stringResource(R.string.duration_minutes, minutes)

    private companion object {
        const val HOLES_PER_ROW = 9
        val HERO_OVERLAP = 36.dp
    }
}

/** Moves a composable up by [amount] and takes that much off the space it uses, so what follows moves up with it. */
private fun Modifier.pullUp(amount: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = amount.roundToPx()
    layout(placeable.width, (placeable.height - shift).coerceAtLeast(0)) { placeable.place(0, -shift) }
}
