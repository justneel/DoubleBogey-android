package com.justneel.golfrangefinder.phone.scorecard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.ui.EndRoundDialog
import com.justneel.golfrangefinder.phone.ui.ScoreMark

/** The score so far, hole by hole, for the round in progress. */
@OptIn(ExperimentalMaterial3Api::class)
class ScorecardUI(
    private val viewModel: ScorecardViewModel,
    private val onBack: () -> Unit,
    private val onFinished: (roundId: String) -> Unit,
    private val onDiscarded: () -> Unit = {},
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(state.finishedRoundId) {
            state.finishedRoundId?.let {
                onFinished(it)
                viewModel.onFinishedHandled()
            }
        }
        LaunchedEffect(state.roundDiscarded) {
            if (state.roundDiscarded) {
                onDiscarded()
                viewModel.onFinishedHandled()
            }
        }
        Content(state)
    }

    @Composable
    fun Content(state: ScorecardViewState) {
        var confirmEnd by remember { mutableStateOf(false) }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(stringResource(R.string.scorecard))
                            state.courseName?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    },
                )
            },
            bottomBar = {
                if (state.hasRound) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { confirmEnd = true }, modifier = Modifier.height(52.dp)) { Text(stringResource(R.string.end_round)) }
                        Button(onClick = onBack, modifier = Modifier.weight(1f).height(52.dp)) { Text(stringResource(R.string.back_to_the_map)) }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when {
                    state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    !state.hasRound -> Text(stringResource(R.string.no_round_in_progress), Modifier.align(Alignment.Center))
                    else -> Card(state)
                }
            }
        }
        if (confirmEnd) {
            EndRoundDialog(
                onSave = { confirmEnd = false; viewModel.onEndRound() },
                onDiscard = { confirmEnd = false; viewModel.onDiscardRound() },
                onCancel = { confirmEnd = false },
            )
        }
    }

    @Composable
    private fun Card(state: ScorecardViewState) {
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Totals(state) }
            item {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column {
                        HeaderRow()
                        state.rows.forEachIndexed { index, row ->
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            HoleRowItem(row)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Totals(state: ScorecardViewState) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                Total(stringResource(R.string.score_label), toParText(state.scoreToPar, state.holesPlayed), Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(44.dp).background(MaterialTheme.colorScheme.outlineVariant).align(Alignment.CenterVertically))
                Total(stringResource(R.string.strokes_label), "${state.strokes}", Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(44.dp).background(MaterialTheme.colorScheme.outlineVariant).align(Alignment.CenterVertically))
                Total(stringResource(R.string.putts_label), "${state.putts}", Modifier.weight(1f))
            }
        }
    }

    @Composable
    private fun Total(label: String, value: String, modifier: Modifier) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
            Text(value, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        }
    }

    @Composable
    private fun HeaderRow() {
        Row(Modifier.fillMaxWidth().background(Color(0xFFF6F9F5)).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val style = MaterialTheme.typography.labelSmall
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(stringResource(R.string.header_hole).uppercase(), Modifier.width(44.dp), style = style, color = muted, letterSpacing = 1.sp)
            Text(stringResource(R.string.header_yards).uppercase(), Modifier.weight(1f), style = style, color = muted, letterSpacing = 1.sp)
            Text(stringResource(R.string.header_par).uppercase(), Modifier.width(46.dp), style = style, color = muted, letterSpacing = 1.sp, textAlign = TextAlign.Center)
            Text(stringResource(R.string.header_putts).uppercase(), Modifier.width(52.dp), style = style, color = muted, letterSpacing = 1.sp, textAlign = TextAlign.Center)
            Text(stringResource(R.string.header_score).uppercase(), Modifier.width(52.dp), style = style, color = muted, letterSpacing = 1.sp, textAlign = TextAlign.Center)
        }
    }

    @Composable
    private fun HoleRowItem(row: ScorecardRow) {
        val current = row.status == HoleStatus.Current
        val upcoming = row.status == HoleStatus.Upcoming
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val textColor = if (upcoming) muted.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface
        Row(
            Modifier.fillMaxWidth().then(if (current) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) else Modifier)
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${row.holeRef}", Modifier.width(44.dp), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = textColor)
            Box(Modifier.weight(1f)) {
                if (current) {
                    Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.primary) {
                        Text(stringResource(R.string.you_are_here), Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                } else {
                    Text("${row.yards}", color = if (upcoming) textColor else muted, fontSize = 14.sp)
                }
            }
            Text(row.par?.toString() ?: "–", Modifier.width(46.dp), textAlign = TextAlign.Center, color = textColor)
            Text(row.putts?.toString() ?: "·", Modifier.width(52.dp), textAlign = TextAlign.Center, color = if (row.putts == null) muted.copy(alpha = 0.6f) else textColor)
            Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) {
                if (upcoming) Text("·", color = muted.copy(alpha = 0.6f)) else ScoreMark(row.strokes, row.par)
            }
        }
    }

    @Composable
    private fun toParText(scoreToPar: Int?, holesPlayed: Int): String = when {
        holesPlayed == 0 -> stringResource(R.string.even_par)
        scoreToPar == null -> "–"
        scoreToPar > 0 -> "+$scoreToPar"
        scoreToPar < 0 -> "$scoreToPar"
        else -> stringResource(R.string.even_par)
    }
}
