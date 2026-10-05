package com.justneel.golfrangefinder.wear.round

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.justneel.golfrangefinder.wear.R

/** What the player can do on the hole map besides read distances. Opened with a long press. */
data class RoundMenuActions(
    val onAddShot: () -> Unit,
    val onOnGreen: () -> Unit,
    /** Moves the round on to the next hole. Null on the last hole. */
    val onNextHole: (() -> Unit)? = null,
    val onOpenScorecard: () -> Unit = {},
    /** Debug controls. Null in release builds. */
    val simulation: SimulationActions? = null,
)

data class SimulationActions(
    val onHit150: () -> Unit,
    val onHit250: () -> Unit,
    val onWalkToGreen: () -> Unit,
    val onWalkToTee: () -> Unit,
)

@Composable
fun RoundMenuUI(actions: RoundMenuActions, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val listState = rememberTransformingLazyColumnState()
    fun act(block: () -> Unit): () -> Unit = { block(); onClose() }

    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item { MenuButton(R.string.menu_add_shot, act(actions.onAddShot)) }
            item { MenuButton(R.string.menu_on_green, act(actions.onOnGreen)) }
            actions.onNextHole?.let { next -> item { MenuButton(R.string.menu_next_hole, act(next)) } }
            // The scorecard replaces the menu, so unlike the other items it doesn't close it afterward.
            item { MenuButton(R.string.menu_scorecard, actions.onOpenScorecard) }
            actions.simulation?.let { sim ->
                item { MenuButton(R.string.sim_hit_150, act(sim.onHit150)) }
                item { MenuButton(R.string.sim_hit_250, act(sim.onHit250)) }
                item { MenuButton(R.string.sim_walk_to_green, act(sim.onWalkToGreen)) }
                item { MenuButton(R.string.sim_walk_to_tee, act(sim.onWalkToTee)) }
            }
            item { MenuButton(R.string.menu_close, onClose, subtle = true) }
        }
    }
}

@Composable
private fun MenuButton(label: Int, onClick: () -> Unit, destructive: Boolean = false, subtle: Boolean = false) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = when {
            destructive -> ButtonDefaults.filledTonalButtonColors()
            subtle -> ButtonDefaults.outlinedButtonColors()
            else -> ButtonDefaults.filledTonalButtonColors()
        },
    ) {
        Text(stringResource(label))
    }
}
