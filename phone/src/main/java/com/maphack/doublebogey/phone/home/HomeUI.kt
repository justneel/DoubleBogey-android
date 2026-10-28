package com.maphack.doublebogey.phone.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import com.maphack.doublebogey.phone.BuildConfig
import com.maphack.doublebogey.phone.debug.WatchReportButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.maphack.doublebogey.shared.handicap.Handicap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maphack.doublebogey.holemap.GolfColors
import com.maphack.doublebogey.phone.R
import com.maphack.doublebogey.phone.ui.EndRoundDialog
import com.maphack.doublebogey.phone.ui.SectionTitle
import com.maphack.doublebogey.phone.ui.WhiteCard
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

private val HeroTop = Color(0xFF1F5A2A)
private val HeroBottom = Color(0xFF0E2E16)
private val OnHero = Color(0xFFF2F6F1)
private val OnHeroMuted = Color(0xFFA9C4AE)
private val OnBright = Color(0xFF052A0D)
private val Over = Color(0xFFD9573F)

/** The first screen: the next round to start or the one in progress, how you've been scoring, and recent rounds. */
class HomeUI(
    private val viewModel: HomeViewModel,
    private val onResumeRound: () -> Unit,
    private val onRoundFinished: (roundId: String) -> Unit,
    private val onOpenRound: (roundId: String) -> Unit,
    private val onSeeAllRounds: () -> Unit,
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        // A round deleted from its detail screen is gone from the recent rounds when this screen comes back.
        LifecycleResumeEffect(Unit) {
            viewModel.refreshHistory()
            onPauseOrDispose {}
        }
        LaunchedEffect(state.finishedRoundId) {
            state.finishedRoundId?.let {
                onRoundFinished(it)
                viewModel.onFinishedHandled()
            }
        }
        LaunchedEffect(state.roundDiscarded) { if (state.roundDiscarded) viewModel.onFinishedHandled() }
        Content(state, onEndRound = viewModel::endRound, onDiscardRound = viewModel::discardRound)
    }

    @Composable
    fun Content(state: HomeViewState, onEndRound: () -> Unit = {}, onDiscardRound: () -> Unit = {}) {
        var confirmEnd by remember { mutableStateOf(false) }
        if (confirmEnd) {
            EndRoundDialog(
                onSave = { confirmEnd = false; onEndRound() },
                onDiscard = { confirmEnd = false; onDiscardRound() },
                onCancel = { confirmEnd = false },
            )
        }
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(state.hourOfDay)
            state.liveRound?.let { LiveCard(it, state.watchConnected.takeIf { state.watchEnabled }, onEnd = { confirmEnd = true }) }
            // Debug builds: a bug report of the watch's screen, right under the round in progress.
            if (BuildConfig.DEBUG) WatchReportButton()
            state.stats?.let { StatCards(it) }
            state.handicap?.let { HandicapCard(it) }
            RecentRounds(state.recentRounds, state.loading)
            Spacer(Modifier.height(8.dp))
        }
    }

    @Composable
    private fun Header(hourOfDay: Int) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    DateFormat.getDateInstance(DateFormat.FULL).format(Date()).substringBeforeLast(','),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                )
                Text(
                    stringResource(
                        when {
                            hourOfDay < 12 -> R.string.greeting_morning
                            hourOfDay < 18 -> R.string.greeting_afternoon
                            else -> R.string.greeting_evening
                        },
                    ),
                    fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }

    @Composable
    private fun Hero(content: @Composable () -> Unit) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.verticalGradient(listOf(HeroTop, HeroBottom))).padding(20.dp),
        ) { content() }
    }

    @Composable
    private fun LiveCard(live: LiveRound, watchConnected: Boolean?, onEnd: () -> Unit) {
        Hero {
            Overline(stringResource(R.string.round_in_progress_overline), dot = true)
            Text(if (live.par != null) stringResource(R.string.live_hole_par, live.holeRef, live.par) else stringResource(R.string.hole_title, live.holeRef), color = OnHero, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
            Text(live.courseName.orEmpty(), color = OnHeroMuted, fontSize = 13.sp)
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                HeroNumber(live.scoreToPar?.let(::signed) ?: "–", stringResource(R.string.thru_holes, live.holesDone))
                HeroNumber("${live.strokes}", stringResource(R.string.stat_strokes))
                HeroNumber("${live.putts}", stringResource(R.string.stat_putts))
            }
            watchConnected?.let { WatchChip(it, Modifier.padding(top = 14.dp)) }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryPill(stringResource(R.string.resume), Modifier.weight(1f), onResumeRound)
                Box(
                    Modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color(0x1FFFFFFF)).clickable(onClick = onEnd).padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(R.string.end), color = OnHero, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            }
        }
    }

    @Composable
    private fun HeroNumber(value: String, label: String) {
        Column {
            Text(value, color = OnHero, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            Text(label, color = OnHeroMuted, fontSize = 12.sp)
        }
    }

    @Composable
    private fun Overline(text: String, dot: Boolean = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (dot) Box(Modifier.padding(end = 8.dp).size(8.dp).background(GolfColors.Green, CircleShape))
            Text(text.uppercase(), color = GolfColors.Green, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }

    @Composable
    private fun WatchChip(connected: Boolean, modifier: Modifier = Modifier) {
        Row(
            modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x1FFFFFFF)).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).background(if (connected) GolfColors.Green else GolfColors.Accent, CircleShape))
            Spacer(Modifier.width(7.dp))
            Text(stringResource(if (connected) R.string.watch_connected else R.string.watch_not_connected), color = OnHero, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    @Composable
    private fun PrimaryPill(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
        Box(
            modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(GolfColors.Green).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = OnBright, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
    }

    @Composable
    private fun StatCards(stats: HomeStats) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(stringResource(R.string.average), stats.averageStrokes?.let { "%.1f".format(it) } ?: "–", stringResource(R.string.last_5_rounds), Modifier.weight(1f))
            StatCard(stringResource(R.string.best), stats.bestStrokes?.toString() ?: "–", stats.bestToPar?.let(::signed).orEmpty(), Modifier.weight(1f))
            StatCard(stringResource(R.string.rounds), "${stats.roundsThisYear}", stringResource(R.string.this_year), Modifier.weight(1f))
        }
    }

    @Composable
    private fun HandicapCard(handicap: HandicapState) {
        val index = handicap.index
        WhiteCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.handicap_index).uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                    Text(
                        if (index != null) "${if (index.value < 0) "+" else ""}${"%.1f".format(abs(index.value))}" else "–",
                        fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    if (index != null) stringResource(R.string.handicap_basis, index.roundsUsed, index.roundsConsidered)
                    else stringResource(R.string.handicap_needs_rounds, Handicap.MIN_ROUNDS, handicap.countingRounds),
                    Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.End,
                )
            }
        }
    }

    @Composable
    private fun StatCard(label: String, value: String, note: String, modifier: Modifier) {
        WhiteCard(modifier) {
            Column(Modifier.padding(14.dp)) {
                Text(label.uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                Text(value, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                Text(note, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }
    }

    @Composable
    private fun RecentRounds(rounds: List<RecentRound>, loading: Boolean) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.recent_rounds), Modifier.weight(1f))
            if (rounds.isNotEmpty()) {
                Text(stringResource(R.string.see_all), Modifier.clickable(onClick = onSeeAllRounds).padding(4.dp), color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (rounds.isEmpty()) {
            if (!loading) Text(stringResource(R.string.no_recent_rounds), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            return
        }
        val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)
        WhiteCard {
            rounds.forEachIndexed { index, round ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                Row(Modifier.fillMaxWidth().clickable { onOpenRound(round.id) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(round.courseName ?: stringResource(R.string.unnamed_course), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            stringResource(R.string.round_row_detail, dateFormat.format(Date(round.startedAtMs)), round.holes, round.putts),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${round.strokes}", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                        round.scoreToPar?.let { Text(signed(it), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (it > 0) Over else MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        }
    }

    private fun signed(n: Int) = when {
        n == 0 -> "E"
        n > 0 -> "+$n"
        else -> "−${abs(n)}"
    }
}
