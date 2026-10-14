package com.justneel.golfrangefinder.wear.round

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.max
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.shared.round.ShotRating
import com.justneel.golfrangefinder.wear.R
import com.justneel.golfrangefinder.holemap.GolfColors

/** Step two of confirming a shot: thumbs up for a good hit, thumbs down for a bad one. */
@Composable
fun RatingUI(
    confirm: ConfirmState,
    onRated: (ShotRating) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(confirm.selectedClub?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
        // A swing other than a full one is named under the club.
        confirm.selectedSwing?.let { Text(it.name, style = MaterialTheme.typography.labelMedium) }
        Text(stringResource(R.string.how_was_the_hit), style = MaterialTheme.typography.labelSmall, color = GolfColors.Muted)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ThumbButton(thumbsUp = false, background = GolfColors.BadHit) { onRated(ShotRating.Bad) }
            ThumbButton(thumbsUp = true, background = GolfColors.GoodHit) { onRated(ShotRating.Good) }
        }
    }
}

@Composable
private fun ThumbButton(thumbsUp: Boolean, background: Color, onClick: () -> Unit) {
    Canvas(
        Modifier.size(68.dp).clip(CircleShape).background(background).clickable(onClick = onClick),
    ) {
        val path = PathParser().parsePathString(THUMB_PATH).toPath()
        // The outline isn't symmetric around its origin, so center it by its bounding box.
        val bounds = path.getBounds()
        val fit = size.minDimension * THUMB_FRACTION / max(bounds.width, bounds.height)
        translate(center.x, center.y) {
            rotate(if (thumbsUp) 0f else 180f, pivot = Offset.Zero) {
                scale(fit, pivot = Offset.Zero) {
                    translate(-bounds.center.x, -bounds.center.y) {
                        drawPath(path, Color.White)
                    }
                }
            }
        }
    }
}

/** How much of the button the thumb fills. */
private const val THUMB_FRACTION = 0.52f

/** A thumb outline, roughly 28 by 36 units, centered on the origin. */
private const val THUMB_PATH = "M-9 4 v-12 h6 l6 -11 q4 -1 4 4 l-1.5 7 h9 q4 0 3 4.5 l-2.5 11 q-1 3.5 -4.5 3.5 h-14z"
