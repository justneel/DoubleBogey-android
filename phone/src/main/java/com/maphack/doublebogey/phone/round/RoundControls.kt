package com.maphack.doublebogey.phone.round

import com.maphack.doublebogey.holemap.WindArrow
import com.maphack.doublebogey.shared.weather.WindKind
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maphack.doublebogey.shared.geo.DistanceUnit
import com.maphack.doublebogey.holemap.GolfColors
import com.maphack.doublebogey.phone.R
import kotlin.math.max

// The round screen draws on the map, so its controls are dark glass with light text, whatever the app's theme.
internal val Glass = Color(0xB30C160F)
internal val GlassBorder = Color(0x24FFFFFF)
internal val SheetColor = Color(0xFF13221A)
internal val OnDark = Color(0xFFF2F6F1)
internal val OnDarkMuted = Color(0xFF9DB3A2)
internal val ControlTint = Color(0x14FFFFFF)
internal val BrightGreen = GolfColors.Green
internal val OnBrightGreen = Color(0xFF052A0D)
internal val GoodHitTint = Color(0xFF2D6A35)
internal val BadHitTint = Color(0xFF7A2A2A)

/** Dark, see-through glass for controls over the map. [solid] makes it nearly opaque, for panels with a lot of text. */
internal fun Modifier.glass(shape: Shape = RoundedCornerShape(22.dp), solid: Boolean = false): Modifier =
    this.clip(shape)
        .background(if (solid) SheetColor.copy(alpha = 0.96f) else Glass, shape)
        .border(BorderStroke(1.dp, GlassBorder), shape)

/** The hole number, par, and length at the top of the map, with a line under them when there is [detail] to add, such as the strokes of a played hole. */
@Composable
internal fun HoleChip(holeRef: Int, par: Int?, lengthYards: Int, modifier: Modifier = Modifier, detail: String? = null, unit: DistanceUnit = DistanceUnit.Yards) {
    Row(modifier.glass().padding(start = 14.dp, end = 18.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(stringResource(R.string.hole_label).uppercase(), color = OnDarkMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("$holeRef", color = OnDark, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp)
        }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.width(1.dp).height(38.dp).background(GlassBorder))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(if (par != null) stringResource(R.string.par_and_yards, par, unit.format(lengthYards)) else unit.format(lengthYards), color = OnDark, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (detail != null) Text(detail, color = OnDarkMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Whether the watch is connected. */
@Composable
internal fun StatusChip(watchConnected: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.glass(RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(if (watchConnected) BrightGreen else GolfColors.Accent, CircleShape))
        Spacer(Modifier.width(7.dp))
        Text(stringResource(R.string.watch), color = OnDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun InfoChip(text: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Text(
        text,
        modifier.glass(RoundedCornerShape(17.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        color = OnDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
    )
}

/**
 * The recommended club. When the climb or drop to the pin changes how far the shot plays, a second line says so, in the route's
 * yellow, with the distance the club was picked for: "Plays like 158 yd · ▲ 8 uphill".
 */
@Composable
internal fun RecommendationChip(recommendation: ClubRecommendationState, modifier: Modifier = Modifier, unit: DistanceUnit = DistanceUnit.Yards) {
    val adjustment = recommendation.adjustmentYards
    val playsLike = recommendation.playsLikeYards
    if (adjustment == null || playsLike == null) {
        InfoChip(stringResource(R.string.recommended_club, recommendation.club), modifier)
        return
    }
    Column(
        modifier.glass(RoundedCornerShape(17.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(stringResource(R.string.recommended_club, recommendation.club), color = OnDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(if (adjustment > 0) R.string.plays_like_uphill else R.string.plays_like_downhill, unit.format(playsLike), unit.fromYards(kotlin.math.abs(adjustment))),
            color = PlaysLikeYellow, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        )
    }
}

/** The wind: an arrow for the way it blows (the pin is up) beside its speed, or "Calm". */
@Composable
internal fun WindIndicator(wind: WindState, modifier: Modifier = Modifier) {
    Row(modifier.glass(RoundedCornerShape(17.dp)).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (wind.kind == WindKind.Calm) {
            Text(stringResource(R.string.wind_calm), color = OnDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        } else {
            WindArrow(wind.towardDegrees, OnDark, size = 18.dp)
            Spacer(Modifier.width(6.dp))
            Text(wind.speed, color = OnDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

private val PlaysLikeYellow = Color(0xFFFFD54F)

/** A round glass button for the controls down the side of the map. */
@Composable
internal fun GlassIconButton(onClick: () -> Unit, contentDescription: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.size(48.dp).glass(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

@Composable
internal fun ScorecardButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassIconButton(onClick, stringResource(R.string.scorecard), modifier) { Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.scorecard), tint = OnDark) }
}

/**
 * On the green, with the panel that saves the hole closed: **Finish tracking** ends the last shot where the player
 * stands, and **Save hole** opens the shots and putts. Without a shot to finish, Save hole is the only button.
 */
@Composable
internal fun GreenActions(canFinishTracking: Boolean, onFinishTracking: () -> Unit, onSaveHole: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (canFinishTracking) {
            Box(
                Modifier.weight(1f).height(54.dp).glass(RoundedCornerShape(27.dp)).clickable(onClick = onFinishTracking),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.finish_tracking), color = OnDark, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
        Box(
            Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp)).background(BrightGreen).clickable(onClick = onSaveHole),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.save_hole), color = OnBrightGreen, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Near the green, with the last shot's end not marked yet: tells the app the ball is where the player stands. */
@Composable
internal fun FinishTrackingButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(48.dp).glass(RoundedCornerShape(24.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(R.string.finish_tracking), color = OnDark, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
}

/** A shot the player tapped on the map, with the way to delete it. */
@Composable
internal fun SelectedShotCard(shot: ShotOnMap, onDelete: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier, unit: DistanceUnit = DistanceUnit.Yards) {
    val title = when {
        shot.yards != null -> stringResource(R.string.shot_summary_yards, shot.strokeNumber, shot.club, unit.format(shot.yards))
        else -> stringResource(R.string.shot_summary, shot.strokeNumber, shot.club)
    }
    Row(
        modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), color = OnDark, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.delete_shot),
            Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onDelete).padding(horizontal = 14.dp, vertical = 10.dp),
            color = BrightGreen, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(R.string.close),
            Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClose).padding(horizontal = 14.dp, vertical = 10.dp),
            color = OnDark, fontSize = 15.sp,
        )
    }
}

/** The two things to do while playing a hole: add a shot the watch missed, or say you're on the green. */
@Composable
internal fun ActionRow(onAddShot: () -> Unit, onOnGreen: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.weight(1f).height(54.dp).glass(RoundedCornerShape(27.dp)).clickable(onClick = onAddShot),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Default.Add, null, tint = OnDark)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.add_shot), color = OnDark, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp)).background(BrightGreen).clickable(onClick = onOnGreen),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.on_the_green), color = OnBrightGreen, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

/** The hole number and shot count at the bottom, with arrows to look at the other holes. */
@Composable
internal fun HoleBar(state: RoundViewState, onPrevious: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(76.dp).glass(RoundedCornerShape(26.dp)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious, enabled = state.canGoToPreviousHole) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_hole), tint = if (state.canGoToPreviousHole) OnDark else OnDarkMuted.copy(alpha = 0.4f))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.hole_title, state.holeRef), color = OnDark, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (state.walkingToTee) {
                    stringResource(R.string.walk_to_tee)
                } else if (state.editingPastHole) {
                    stringResource(R.string.edit_score)
                } else if (state.isCurrentHole) {
                    stringResource(R.string.next_shot_and_strokes, state.strokeNumber, state.shotsOnHole)
                } else {
                    stringResource(R.string.viewing_hole, state.holeRef)
                },
                color = OnDarkMuted, fontSize = 12.sp,
            )
        }
        IconButton(onClick = onNext, enabled = state.canGoToNextHole) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_hole), tint = if (state.canGoToNextHole) OnDark else OnDarkMuted.copy(alpha = 0.4f))
        }
    }
}

/**
 * On the green: the shots it took to get there and the putts, each with a stepper, and the button that scores the
 * hole. The shots start at what the watch recorded, so a shot it missed can be added.
 */
@Composable
internal fun PuttsPanel(state: RoundViewState, onShotsChanged: (Int) -> Unit, onPuttsChanged: (Int) -> Unit, onSave: () -> Unit, modifier: Modifier = Modifier, onPenaltiesChanged: (Int) -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), solid = true).padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            buildAnnotatedString {
                append(stringResource(R.string.hole_title, state.holeRef))
                if (state.par != null) {
                    withStyle(SpanStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OnDarkMuted)) {
                        append(" · ")
                        append(stringResource(R.string.par_label, state.par))
                    }
                }
            },
            color = OnDark, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
        )
        Spacer(Modifier.height(8.dp))
        Counter(stringResource(R.string.shots), state.shotsToGreen, stringResource(R.string.fewer_shots), stringResource(R.string.more_shots), onShotsChanged)
        Spacer(Modifier.height(4.dp))
        Counter(stringResource(R.string.putts), state.putts, stringResource(R.string.fewer_putts), stringResource(R.string.more_putts), onPuttsChanged)
        Spacer(Modifier.height(8.dp))
        PenaltyRow(state.penalties, onPenaltiesChanged)
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(BrightGreen).clickable(onClick = onSave),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                pluralStringResource(R.plurals.save_hole_strokes, state.holeStrokes, state.holeStrokes),
                color = OnBrightGreen, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** The penalty strokes on the hole, in a short row under the larger counters, since most holes have none. */
@Composable
private fun PenaltyRow(value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.penalty_strokes).uppercase(), Modifier.weight(1f), color = OnDarkMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StepperButton("−", stringResource(R.string.fewer_penalties)) { onChange(-1) }
            Text("$value", color = OnDark, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.width(44.dp))
            StepperButton("+", stringResource(R.string.more_penalties)) { onChange(1) }
        }
    }
}

/** A label over a number with a minus and a plus beside it. */
@Composable
private fun Counter(label: String, value: Int, lessDescription: String, moreDescription: String, onChange: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label.uppercase(), color = OnDarkMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            StepperButton("−", lessDescription) { onChange(-1) }
            Text("$value", color = OnDark, fontSize = 60.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.width(100.dp))
            StepperButton("+", moreDescription) { onChange(1) }
        }
    }
}

@Composable
private fun StepperButton(label: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(ControlTint).clickable(onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = OnDark, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    }
}

/** The contents of the sheet that adds a shot by hand: which club, then how the hit was (or Cancel and Save, with rating off). */
@Composable
internal fun ConfirmSheetContent(
    confirm: ConfirmState,
    onClubSelected: (String) -> Unit,
    onRated: (com.maphack.doublebogey.shared.round.ShotRating) -> Unit,
    onSave: () -> Unit = {},
    onCancel: () -> Unit = {},
    onSwingSelected: (String?) -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
        Text(stringResource(R.string.shot_number, confirm.strokeNumber), color = OnDark, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.which_club), color = OnDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        val suggested = confirm.clubs.firstOrNull { it.id == confirm.suggestedClubId }
        val hint = when {
            confirm.yardsToPin != null && suggested != null -> stringResource(R.string.yards_to_pin_suggested, confirm.unit.format(confirm.yardsToPin), suggested.name)
            confirm.yardsToPin != null -> stringResource(R.string.yards_to_pin, confirm.unit.format(confirm.yardsToPin))
            else -> null
        }
        hint?.let { Text(it, color = OnDarkMuted, fontSize = 13.sp) }
        Spacer(Modifier.height(10.dp))
        confirm.clubs.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { club ->
                    val selected = club.id == confirm.selectedClub?.id
                    val highlighted = selected || (confirm.selectedClub == null && club.id == confirm.suggestedClubId)
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (highlighted) BrightGreen else ControlTint)
                            .clickable { onClubSelected(club.id) },
                        contentAlignment = Alignment.Center,
                    ) { Text(club.shortName, color = if (highlighted) OnBrightGreen else OnDark, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        // A club with swings asks how it was swung. The suggested club counts until another is picked, and the suggested swing with it.
        val activeClub = confirm.selectedClub ?: suggested
        if (activeClub != null && activeClub.swings.isNotEmpty()) {
            val highlightedSwingId = when {
                confirm.swingPicked -> confirm.selectedSwingId
                activeClub.id == confirm.suggestedClubId -> confirm.suggestedSwingId
                else -> null
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.which_swing), color = OnDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            // Full swing first, then the club's swings, two to a row so the names fit.
            val choices = listOf<SwingOption?>(null) + activeClub.swings
            choices.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { swing ->
                        val highlighted = swing?.id == highlightedSwingId
                        Column(
                            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (highlighted) BrightGreen else ControlTint)
                                .clickable { onSwingSelected(swing?.id) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text(swing?.name ?: stringResource(R.string.full_swing), color = if (highlighted) OnBrightGreen else OnDark, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(
                                confirm.unit.format(swing?.carryYards ?: activeClub.carryYards),
                                color = if (highlighted) OnBrightGreen else OnDarkMuted, fontSize = 12.sp,
                            )
                        }
                    }
                    repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        // With rating off in Settings, there is nothing to rate: Cancel and Save close the sheet or save the shot.
        if (!confirm.rateHits) {
            Spacer(Modifier.height(10.dp))
            // The suggested club counts until another is picked.
            val canSave = confirm.selectedClub != null || confirm.suggestedClubId != null
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(18.dp)).background(ControlTint).clickable(onClick = onCancel),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(R.string.cancel), color = OnDark, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                Box(
                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (canSave) BrightGreen else ControlTint)
                        .then(if (canSave) Modifier.clickable(onClick = onSave) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(R.string.save), color = if (canSave) OnBrightGreen else OnDarkMuted.copy(alpha = 0.5f), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        } else {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.how_was_the_hit), color = OnDark, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(12.dp))
            // The suggested club counts until another is picked, so one tap on a thumb confirms the shot.
            val enabled = confirm.selectedClub != null || confirm.suggestedClubId != null
            Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RatingButton(thumbsUp = false, background = BadHitTint, enabled = enabled, description = stringResource(R.string.bad_hit)) { onRated(com.maphack.doublebogey.shared.round.ShotRating.Bad) }
                RatingButton(thumbsUp = true, background = GoodHitTint, enabled = enabled, description = stringResource(R.string.good_hit)) { onRated(com.maphack.doublebogey.shared.round.ShotRating.Good) }
            }
        }
    }
}

@Composable
private fun RatingButton(thumbsUp: Boolean, background: Color, enabled: Boolean, description: String, onClick: () -> Unit) {
    Box(
        Modifier.width(118.dp).height(72.dp).clip(RoundedCornerShape(24.dp))
            .background(if (enabled) background else ControlTint)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { ThumbIcon(thumbsUp, if (enabled) Color.White else OnDarkMuted.copy(alpha = 0.5f)) }
}

/** A thumb outline, drawn from the same path the watch uses. */
@Composable
internal fun ThumbIcon(thumbsUp: Boolean, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(34.dp)) {
        val path = PathParser().parsePathString(THUMB_PATH).toPath()
        // The outline isn't symmetric around its origin, so center it by its bounding box.
        val bounds = path.getBounds()
        val fit = size.minDimension / max(bounds.width, bounds.height)
        translate(center.x, center.y) {
            rotate(if (thumbsUp) 0f else 180f, pivot = Offset.Zero) {
                scale(fit, pivot = Offset.Zero) {
                    translate(-bounds.center.x, -bounds.center.y) { drawPath(path, color) }
                }
            }
        }
    }
}

/** A thumb outline, roughly 28 by 36 units, centered on the origin. */
private const val THUMB_PATH = "M-9 4 v-12 h6 l6 -11 q4 -1 4 4 l-1.5 7 h9 q4 0 3 4.5 l-2.5 11 q-1 3.5 -4.5 3.5 h-14z"

/** The round button that opens the simulation arrows. Debug builds only. */
@Composable
internal fun SimulateButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassIconButton(onClick, stringResource(R.string.simulate_location), modifier) {
        Icon(Icons.Default.Place, stringResource(R.string.simulate_location), tint = OnDark)
    }
}

/**
 * Debug controls for testing away from the course: four arrows that move a virtual player across the screen while
 * they're held. The longer an arrow is held, the faster the player moves ([SimulationSpeed]). The watch follows the
 * same player. [onInteract] is called while the player uses the pad, so the screen can hide it after a few quiet seconds.
 */
@Composable
internal fun SimulationPad(
    onStep: (SimulationDirection, meters: Double) -> Unit,
    onInteract: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.glass(RoundedCornerShape(36.dp), solid = true).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ArrowButton(Icons.Default.KeyboardArrowUp, SimulationDirection.Up, onStep, onInteract)
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArrowButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, SimulationDirection.Left, onStep, onInteract)
            Spacer(Modifier.size(56.dp))
            ArrowButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, SimulationDirection.Right, onStep, onInteract)
        }
        ArrowButton(Icons.Default.KeyboardArrowDown, SimulationDirection.Down, onStep, onInteract)
    }
}

/** An arrow that steps once a press, then every [SimulationSpeed.STEP_INTERVAL_MS] while it's held, with longer steps the longer it's held. */
@Composable
private fun ArrowButton(icon: ImageVector, direction: SimulationDirection, onStep: (SimulationDirection, Double) -> Unit, onInteract: () -> Unit) {
    val scope = rememberCoroutineScope()
    val currentStep by rememberUpdatedState(onStep)
    val currentInteract by rememberUpdatedState(onInteract)
    Box(
        Modifier.size(56.dp).padding(4.dp).clip(CircleShape).background(ControlTint).pointerInput(direction) {
            detectTapGestures(onPress = {
                val repeat = scope.launch {
                    var heldMs = 0L
                    while (true) {
                        currentStep(direction, SimulationSpeed.metersPerStep(heldMs))
                        currentInteract()
                        delay(SimulationSpeed.STEP_INTERVAL_MS)
                        heldMs += SimulationSpeed.STEP_INTERVAL_MS
                    }
                }
                tryAwaitRelease()
                repeat.cancel()
            })
        },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, direction.name, tint = OnDark, modifier = Modifier.size(30.dp)) }
}

/** How long the arrows stay on screen after the last touch. */
internal const val PAD_HIDE_DELAY_MS = 4_000L
