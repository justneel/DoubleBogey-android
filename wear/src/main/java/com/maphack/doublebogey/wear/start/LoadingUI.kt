package com.maphack.doublebogey.wear.start

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.maphack.doublebogey.wear.R

/**
 * The screen shown while the app looks for a round and opens it: the app's pin in the middle of the screen, slowly
 * pulsing. It is the same pin as the system splash screen before it, so the app starts without a visible change. The
 * app start and the round screen both use it, so one doesn't flash into the other.
 */
class LoadingUI {
    @Composable
    fun Content() {
        val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(PULSE_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "pulse",
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(140.dp).scale(0.94f + 0.06f * pulse).alpha(0.65f + 0.35f * pulse),
            )
        }
    }

    private companion object {
        const val PULSE_MS = 1_400
    }
}
