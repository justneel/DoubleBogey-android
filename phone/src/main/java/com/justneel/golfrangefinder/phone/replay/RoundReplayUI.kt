package com.justneel.golfrangefinder.phone.replay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.holemap.HoleMap
import com.justneel.golfrangefinder.holemap.ShotMarker
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.round.BadHitTint
import com.justneel.golfrangefinder.phone.round.BrightGreen
import com.justneel.golfrangefinder.phone.round.GlassIconButton
import com.justneel.golfrangefinder.phone.round.GoodHitTint
import com.justneel.golfrangefinder.phone.round.HoleChip
import com.justneel.golfrangefinder.phone.round.OnBrightGreen
import com.justneel.golfrangefinder.phone.round.OnDark
import com.justneel.golfrangefinder.phone.round.OnDarkMuted
import com.justneel.golfrangefinder.phone.round.glass
import com.justneel.golfrangefinder.phone.round.scoreName
import com.justneel.golfrangefinder.shared.round.ShotRating
import com.justneel.golfrangefinder.shared.scene.HoleLayout
import com.justneel.golfrangefinder.shared.scene.SceneFrame
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/**
 * A saved round played back on the hole map: the ball flies from each shot to the next, with the club at every spot it
 * was hit from, and each hole ends on its score. The player can pause, drag to any point of a hole, and jump to
 * another hole.
 */
class RoundReplayUI(
    private val viewModel: RoundReplayViewModel,
    private val onBack: () -> Unit,
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        // The clock that moves the ball runs only while playing.
        LaunchedEffect(state.playing) {
            if (!state.playing) return@LaunchedEffect
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                viewModel.onTick((now - last) / 1_000_000L)
                last = now
            }
        }
        Content(state)
    }

    @Composable
    fun Content(state: RoundReplayViewState) {
        Box(Modifier.fillMaxSize().background(GolfColors.Rough)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = BrightGreen)
                state.notFound -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.replay_unavailable), color = OnDark, fontSize = 16.sp)
                    TextButton(onClick = onBack) { Text(stringResource(R.string.back), color = BrightGreen) }
                }
                else -> Replay(state)
            }
        }
    }

    @Composable
    private fun Replay(state: RoundReplayViewState) {
        val current = state.current ?: return
        val hole = current.hole
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val unitsPerDp = SCENE_WIDTH / maxWidth.value
            val frame = remember(maxWidth, maxHeight, statusBar, navigationBar) {
                SceneFrame(
                    width = SCENE_WIDTH,
                    height = maxHeight.value * unitsPerDp,
                    mapLeft = SIDE_MARGIN_UNITS,
                    mapTop = (statusBar.value + TOP_CONTROLS_DP) * unitsPerDp,
                    mapRight = SCENE_WIDTH - SIDE_MARGIN_UNITS,
                    mapBottom = (maxHeight.value - navigationBar.value - BOTTOM_CONTROLS_DP) * unitsPerDp,
                )
            }
            // The map holds still, the hole's own way up from the tee, and fits every spot the ball visits. Only the ball moves.
            val scene = remember(current, frame) {
                HoleLayout.build(
                    hole, hole.tee, frame = frame,
                    upBearing = HoleLayout.upBearing(hole, hole.tee),
                    alsoShow = current.replay.legs.flatMap { listOf(it.from, it.to) },
                )
            }
            val placement = scene.placement
            val replay = current.replay
            val markers = replay.legs.take(replay.shotsHitAt(state.progress)).map {
                ShotMarker(placement.toScreen(it.from), state.club(it.shot.clubId).shortName)
            }
            HoleMap(
                scene, state.imagery, Modifier.fillMaxSize(),
                shots = markers,
                ball = replay.ballAt(state.progress)?.let { placement.toScreen(it) },
                trailToPlayer = false,
                showPlayer = false,
                showDistances = false,
                showLineOfPlay = false,
                fairwayMarginMeters = FAIRWAY_MARGIN_METERS,
            )

            Box(Modifier.fillMaxWidth().height(statusBar + 190.dp).background(Brush.verticalGradient(listOf(Color(0xD1050A06), Color.Transparent))))
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(navigationBar + 250.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6050A06)))),
            )
            if (state.imagery != null) {
                Text(
                    stringResource(R.string.imagery_attribution),
                    Modifier.align(Alignment.BottomCenter).padding(bottom = navigationBar + 2.dp),
                    color = Color.White.copy(alpha = 0.55f), fontSize = 8.sp,
                )
            }

            Column(Modifier.padding(top = statusBar + 8.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
                    HoleChip(hole.ref, current.score.par ?: hole.par, hole.lengthYards.roundToInt())
                    GlassIconButton(onBack, stringResource(R.string.back)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = OnDark)
                    }
                }
                HoleStrip(state, Modifier.padding(top = 12.dp))
            }

            Column(
                Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = navigationBar + 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Caption(state)
                Controls(state)
            }
        }
    }

    /** The holes of the round as a row of numbers, to jump to one. The hole on the map stays in view. */
    @Composable
    private fun HoleStrip(state: RoundReplayViewState, modifier: Modifier = Modifier) {
        val listState = rememberLazyListState()
        LaunchedEffect(state.holeIndex) { listState.animateScrollToItem((state.holeIndex - 2).coerceAtLeast(0)) }
        LazyRow(modifier, state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(state.holes) { index, entry ->
                val selected = index == state.holeIndex
                Box(
                    Modifier.size(40.dp).glass(CircleShape, solid = selected)
                        .then(if (selected) Modifier.background(BrightGreen, CircleShape) else Modifier)
                        .clickable { viewModel.onHoleSelected(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${entry.hole.ref}", color = if (selected) OnBrightGreen else OnDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    /** What the ball is doing: the shot under way, or the hole's score once the last shot has landed. */
    @Composable
    private fun Caption(state: RoundReplayViewState) {
        val current = state.current ?: return
        val legs = current.replay.legs
        val index = current.replay.legIndexAt(state.progress)
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp)).padding(horizontal = 18.dp, vertical = 12.dp)) {
            when {
                index == null -> Text(stringResource(R.string.replay_no_shots), color = OnDark, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                state.holeFinished -> {
                    val strokes = current.score.strokes
                    val par = current.score.par
                    Text(
                        if (par != null) stringResource(R.string.replay_hole_result, current.hole.ref, scoreName(strokes, par)) else stringResource(R.string.hole_number, current.hole.ref),
                        color = OnDark, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        stringResource(
                            R.string.replay_hole_strokes,
                            pluralStringResource(R.plurals.round_strokes_short, strokes, strokes),
                            stringResource(R.string.putts_count, current.score.putts),
                        ),
                        color = OnDarkMuted, fontSize = 14.sp,
                    )
                }
                else -> {
                    val shot = legs[index].shot
                    Text(
                        stringResource(R.string.replay_shot_title, shot.strokeNumber, legs.size, state.clubAndSwing(shot)),
                        color = OnDark, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val distance = shot.distanceYards?.let { stringResource(R.string.yards, it) } ?: stringResource(R.string.distance_unknown)
                        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(shot.timestampMs))
                        Text(stringResource(R.string.replay_shot_detail, distance, time), color = OnDarkMuted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(
                            stringResource(if (shot.rating == ShotRating.Good) R.string.good_hit else R.string.bad_hit),
                            Modifier.background(if (shot.rating == ShotRating.Good) GoodHitTint else BadHitTint, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                            color = OnDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun Controls(state: RoundReplayViewState) {
        val length = state.current?.replay?.length ?: 0.0
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp)).padding(horizontal = 8.dp, vertical = 6.dp)) {
            if (length > 0.0) {
                val description = stringResource(R.string.replay_position)
                Slider(
                    value = state.progress.coerceAtMost(length).toFloat(),
                    onValueChange = { viewModel.onSeek(it.toDouble()) },
                    valueRange = 0f..length.toFloat(),
                    modifier = Modifier.padding(horizontal = 10.dp).semantics { contentDescription = description },
                    colors = SliderDefaults.colors(thumbColor = BrightGreen, activeTrackColor = BrightGreen, inactiveTrackColor = Color(0x33FFFFFF)),
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = viewModel::onPreviousHole, enabled = state.canGoToPrevious) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_hole), tint = if (state.canGoToPrevious) OnDark else OnDarkMuted.copy(alpha = 0.4f))
                }
                Box(
                    Modifier.size(56.dp).background(BrightGreen, CircleShape).clickable(onClick = viewModel::onPlayPause),
                    contentAlignment = Alignment.Center,
                ) { PlayPauseIcon(playing = state.playing, description = stringResource(if (state.playing) R.string.replay_pause else R.string.replay_play)) }
                IconButton(onClick = viewModel::onNextHole, enabled = state.canGoToNext) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_hole), tint = if (state.canGoToNext) OnDark else OnDarkMuted.copy(alpha = 0.4f))
                }
            }
        }
    }

    /** A play triangle, or two pause bars. The core icon set has neither. */
    @Composable
    private fun PlayPauseIcon(playing: Boolean, description: String) {
        Canvas(Modifier.size(24.dp).semantics { contentDescription = description }) {
            if (playing) {
                val bar = size.width * 0.28f
                drawRect(OnBrightGreen, Offset(size.width * 0.14f, size.height * 0.1f), androidx.compose.ui.geometry.Size(bar, size.height * 0.8f))
                drawRect(OnBrightGreen, Offset(size.width * 0.58f, size.height * 0.1f), androidx.compose.ui.geometry.Size(bar, size.height * 0.8f))
            } else {
                drawPath(
                    Path().apply {
                        moveTo(size.width * 0.2f, size.height * 0.08f)
                        lineTo(size.width * 0.9f, size.height * 0.5f)
                        lineTo(size.width * 0.2f, size.height * 0.92f)
                        close()
                    },
                    OnBrightGreen,
                )
            }
        }
    }

    private companion object {
        /** The same scene the round screen uses, so the map's labels and lines are the same size. */
        const val SCENE_WIDTH = 200.0
        const val SIDE_MARGIN_UNITS = 22.0
        const val FAIRWAY_MARGIN_METERS = 15f

        /** Room under the status bar for the hole chip and the row of holes, and above the bottom edge for the caption and controls. */
        const val TOP_CONTROLS_DP = 190f
        const val BOTTOM_CONTROLS_DP = 250f
    }
}
