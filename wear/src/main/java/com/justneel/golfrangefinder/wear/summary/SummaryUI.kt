package com.justneel.golfrangefinder.wear.summary

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.wear.R
import com.justneel.golfrangefinder.holemap.GolfColors
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** What you shot, shown after the round ends: the total, what went well, and what the watch measured. */
class SummaryUI(
    private val viewModel: SummaryViewModel,
    private val onDone: () -> Unit,
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: SummaryViewState) {
        val listState = rememberTransformingLazyColumnState()
        ScreenScaffold(scrollState = listState) { contentPadding ->
            TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
                item { ListHeader { Text(stringResource(R.string.round_complete)) } }
                state.round?.let { round ->
                    item {
                        Text(
                            "${round.totalStrokes}",
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    round.scoreToPar?.let { toPar ->
                        item {
                            Text(
                                signed(toPar),
                                style = MaterialTheme.typography.titleMedium,
                                // Only a score under par is colored. Over par is the same quiet color as the rest.
                                color = if (toPar < 0) MaterialTheme.colorScheme.primary else GolfColors.Muted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (state.parsOrBetter > 0) {
                        item {
                            Text(
                                pluralStringResource(R.plurals.pars_or_better, state.parsOrBetter, state.parsOrBetter),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                state.exercise?.let { exercise ->
                    exercise.steps?.takeIf { it > 0 }?.let { steps ->
                        item { Measure(stringResource(R.string.steps_measure, NumberFormat.getIntegerInstance().format(steps))) }
                    }
                    exercise.distanceMiles?.takeIf { it > 0.0 }?.let { miles ->
                        item { Measure(stringResource(R.string.miles_measure, "%.1f".format(Locale.US, miles))) }
                    }
                    exercise.caloriesKcal?.takeIf { it > 0.0 }?.let { kcal ->
                        item { Measure(stringResource(R.string.calories_measure, kcal.roundToInt())) }
                    }
                    exercise.averageBpm?.let { bpm ->
                        item { Measure(stringResource(R.string.heart_rate_measure, bpm)) }
                    }
                }
                item { Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) } }
            }
        }
    }

    @Composable
    private fun Measure(text: String) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = GolfColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }

    /** A score against par: E, +2, or −1. */
    private fun signed(n: Int) = when {
        n == 0 -> "E"
        n > 0 -> "+$n"
        else -> "−${abs(n)}"
    }
}
