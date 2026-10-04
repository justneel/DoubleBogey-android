package com.justneel.golfrangefinder.phone.round

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.holemap.HoleMap
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.shared.round.HolePhase
import com.justneel.golfrangefinder.shared.scene.HoleLayout
import com.justneel.golfrangefinder.shared.scene.SceneFrame

/**
 * The screen for a round in progress: the hole map, with the controls for the shots and putts over it. The map is
 * the same one the watch draws, laid out for the phone's screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
class RoundUI(
    private val viewModel: RoundViewModel,
    private val onLeave: () -> Unit,
    private val onFinished: (roundId: String) -> Unit,
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        LocationPermission(onGranted = viewModel::startLocationUpdates)
        LightStatusBarIcons()
        LaunchedEffect(state.finishedRoundId) {
            state.finishedRoundId?.let {
                onFinished(it)
                viewModel.onFinishedHandled()
            }
        }
        Content(state)
    }

    @Composable
    fun Content(state: RoundViewState) {
        Box(Modifier.fillMaxSize().background(GolfColors.Rough)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = GolfColors.Green)
                !state.hasRound -> NoRound()
                else -> HoleScreen(state)
            }
        }
    }

    @Composable
    private fun NoRound() {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(stringResource(R.string.no_round_in_progress), color = OnDark, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = onLeave) { Text(stringResource(R.string.back_to_courses), color = BrightGreen) }
        }
    }

    @Composable
    private fun HoleScreen(state: RoundViewState) {
        val hole = state.hole ?: return
        var menuOpen by remember { mutableStateOf(false) }
        var confirmEnd by remember { mutableStateOf(false) }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

            // The map is laid out in a scene 200 units wide, as tall as the screen is relative to its width. Its area
            // stops short of the chips at the top and the buttons at the bottom, so nothing important sits under them.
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
            // Looking at another hole, or before the first GPS fix, the map starts at the tee.
            val player = state.position.takeIf { state.isCurrentHole } ?: hole.tee
            val scene = remember(hole, player, frame, state.accuracyMeters) {
                HoleLayout.build(hole, player, frame = frame, accuracyMeters = state.accuracyMeters?.toDouble())
            }
            HoleMap(scene, state.imagery, Modifier.fillMaxSize())

            // Dim the top and bottom so the controls stay readable over bright imagery.
            Box(Modifier.fillMaxWidth().height(statusBar + 150.dp).background(Brush.verticalGradient(listOf(Color(0xD1050A06), Color.Transparent))))
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(navigationBar + 260.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6050A06)))),
            )

            // Top: the hole, the watch and GPS, and the last shot.
            Column(Modifier.padding(top = statusBar + 8.dp, start = 14.dp, end = 14.dp)) {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HoleChip(state.holeRef, state.par, state.lengthYards)
                    Column(horizontalAlignment = Alignment.End) {
                        StatusChip(state.watchConnected, state.accuracyMeters.takeIf { state.position != null })
                        Box(Modifier.padding(top = 10.dp)) {
                            MoreButton(onClick = { menuOpen = true })
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.end_round)) }, onClick = { menuOpen = false; confirmEnd = true })
                            }
                        }
                    }
                }
                state.lastShotYards?.takeIf { state.isCurrentHole }?.let { InfoChip(stringResource(R.string.last_shot_yards, it), Modifier.padding(top = 8.dp)) }
                state.confirm?.takeIf { it.dismissed }?.let {
                    InfoChip(stringResource(R.string.confirm_shot), Modifier.padding(top = 8.dp), onClick = viewModel::onConfirmReopened)
                }
            }

            // Bottom: what you can do next depends on where you are in the hole.
            Column(
                Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = navigationBar + 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    !state.isCurrentHole -> {
                        InfoChip(stringResource(R.string.back_to_hole, state.currentHoleRef), onClick = viewModel::onBackToCurrentHole)
                        HoleBar(state, viewModel::onPreviousHole, viewModel::onNextHole)
                    }
                    state.phase == HolePhase.OnGreen -> PuttsPanel(state, viewModel::onPuttsChanged, viewModel::onSaveHole)
                    state.phase == HolePhase.HoleComplete -> {
                        HoleSavedPanel(state, viewModel::onStartNextHole)
                        HoleBar(state, viewModel::onPreviousHole, viewModel::onNextHole)
                    }
                    else -> {
                        ActionRow(viewModel::onAddShot, viewModel::onMarkOnGreen)
                        HoleBar(state, viewModel::onPreviousHole, viewModel::onNextHole)
                    }
                }
            }
        }

        state.confirm?.takeIf { !it.dismissed }?.let { confirm ->
            ModalBottomSheet(
                onDismissRequest = viewModel::onConfirmDismissed,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = SheetColor,
                contentColor = OnDark,
            ) {
                ConfirmSheetContent(confirm, viewModel::onClubSelected, viewModel::onShotRated, viewModel::onNotAShot)
            }
        }

        if (confirmEnd) {
            AlertDialog(
                onDismissRequest = { confirmEnd = false },
                title = { Text(stringResource(R.string.end_round_question)) },
                text = { Text(stringResource(R.string.end_round_message)) },
                confirmButton = { TextButton(onClick = { confirmEnd = false; viewModel.onEndRound() }) { Text(stringResource(R.string.end_round)) } },
                dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }

    private companion object {
        /** The map is laid out in a scene this many units wide, like the watch's. Labels and the GPS circle are sized to it. */
        const val SCENE_WIDTH = 200.0
        const val SIDE_MARGIN_UNITS = 22.0

        /** Room for the chips under the status bar, and for the buttons and hole bar above the bottom edge. */
        const val TOP_CONTROLS_DP = 130f
        const val BOTTOM_CONTROLS_DP = 190f
    }
}

/** Asks for location permission if the phone doesn't have it, so the map can follow the player. */
@Composable
private fun LocationPermission(onGranted: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onGranted() }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
}

/** The map is dark, so the status bar icons are light while this screen shows. */
@Composable
private fun LightStatusBarIcons() {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previous = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { previous?.let { controller.isAppearanceLightStatusBars = it } }
    }
}

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}
