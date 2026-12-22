package com.maphack.doublebogey.phone.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontFamily
import android.content.ClipData
import kotlinx.coroutines.launch
import androidx.health.connect.client.PermissionController
import com.maphack.doublebogey.phone.data.health.HealthConnectExerciseWriter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maphack.doublebogey.phone.Fail
import com.maphack.doublebogey.phone.debug.WatchReportRow
import com.maphack.doublebogey.phone.Loading
import com.maphack.doublebogey.phone.R
import com.maphack.doublebogey.phone.Success
import com.maphack.doublebogey.phone.ui.SectionTitle
import com.maphack.doublebogey.phone.ui.WhiteCard
import com.maphack.doublebogey.shared.api.ApiException
import com.maphack.doublebogey.shared.handicap.Handicap
import com.maphack.doublebogey.shared.settings.TrackingTuning
import com.maphack.doublebogey.shared.settings.WatchSettings

/** The app's settings: the watch, how shots are recorded, the credits and licenses, and, in debug builds, the debug switches. */
class SettingsUI(
    private val viewModel: SettingsViewModel,
    private val onOpenDebugLog: () -> Unit = {},
    private val onOpenLicenses: () -> Unit = {},
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        // Health Connect shows its own permission screen. The switch turns on only if every permission is granted.
        val askPermissions = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
            viewModel.onRecordExerciseChanged(granted.containsAll(HealthConnectExerciseWriter.PERMISSIONS))
        }
        Content(state, onRecordExerciseChange = { enabled ->
            if (enabled) askPermissions.launch(HealthConnectExerciseWriter.PERMISSIONS) else viewModel.onRecordExerciseChanged(false)
        })
    }

    @Composable
    fun Content(state: SettingsViewState, onRecordExerciseChange: (Boolean) -> Unit = {}) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.settings), Modifier.padding(top = 8.dp),
                fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground,
            )
            WhiteCard {
                SwitchRow(stringResource(R.string.setting_watch_title), stringResource(R.string.setting_watch_hint), state.watchEnabled, viewModel::onWatchEnabledChanged)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_auto_shots_title), stringResource(R.string.setting_auto_shots_hint), state.autoShotTracking, viewModel::onAutoShotTrackingChanged)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_rate_title), stringResource(R.string.setting_rate_hint), state.rateHits, viewModel::onRateHitsChanged)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_recommend_title), stringResource(R.string.setting_recommend_hint), state.recommendClub, viewModel::onRecommendClubChanged)
                if (state.playsLikeAllowed) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SwitchRow(stringResource(R.string.setting_plays_like_title), stringResource(R.string.setting_plays_like_hint), state.playsLike, viewModel::onPlaysLikeChanged)
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_wind_title), stringResource(R.string.setting_wind_hint), state.showWind, viewModel::onShowWindChanged)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_swing_vibration_title), stringResource(R.string.setting_swing_vibration_hint), state.swingVibration, viewModel::onSwingVibrationChanged)
                if (state.imageryAllowed) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SwitchRow(stringResource(R.string.setting_imagery_title), stringResource(R.string.setting_imagery_hint), state.aerialImagery, viewModel::onAerialImageryChanged)
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_watch_zoom_title), stringResource(R.string.setting_watch_zoom_hint), state.watchPinchZoom, viewModel::onWatchPinchZoomChanged)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_watch_pan_title), stringResource(R.string.setting_watch_pan_hint), state.watchPanMap, viewModel::onWatchPanMapChanged)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_watch_measure_title), stringResource(R.string.setting_watch_measure_hint), state.watchTapToMeasure, viewModel::onWatchTapToMeasureChanged)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_use_meters_title), stringResource(R.string.setting_use_meters_hint), state.useMeters, viewModel::onUseMetersChanged)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_walk_to_tee_title), stringResource(R.string.setting_walk_to_tee_hint), state.showWalkToTee, viewModel::onShowWalkToTeeChanged)
                if (state.showWalkToTee) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SwitchRow(stringResource(R.string.setting_walk_on_paths_title), stringResource(R.string.setting_walk_on_paths_hint), state.walkOnPaths, viewModel::onWalkOnPathsChanged)
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_shot_markers_title), stringResource(R.string.setting_shot_markers_hint), state.showShotMarkers, viewModel::onShowShotMarkersChanged)
                if (state.showShotMarkers) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SwitchRow(stringResource(R.string.setting_shot_markers_watch_title), stringResource(R.string.setting_shot_markers_watch_hint), state.showShotMarkersOnWatch, viewModel::onShowShotMarkersOnWatchChanged)
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_watch_keep_on_title), stringResource(R.string.setting_watch_keep_on_hint), state.keepWatchScreenOn, viewModel::onKeepWatchScreenOnChanged)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(stringResource(R.string.setting_watch_auto_return_title), stringResource(R.string.setting_watch_auto_return_hint), state.watchMapAutoReturn, viewModel::onWatchMapAutoReturnChanged)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                MaxScoreRow(state.maxScoreOverPar)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(
                    stringResource(R.string.setting_exercise_title),
                    stringResource(if (state.healthAvailable) R.string.setting_exercise_hint else R.string.setting_exercise_unavailable),
                    state.recordExercise, onRecordExerciseChange, enabled = state.healthAvailable || state.recordExercise,
                )
            }
            WhiteCard {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(stringResource(R.string.setting_licenses_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(stringResource(R.string.setting_licenses_hint), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = onOpenLicenses) { Text(stringResource(R.string.setting_licenses_open)) }
                }
            }
            if (state.installId.isNotEmpty()) InstallId(state.installId)
            if (state.showDebug) Debug(state)
        }
    }

    /** The ID that new features are rolled out by. Copying it lets someone add this install to a feature's early-access list. */
    @Composable
    private fun InstallId(installId: String) {
        val clipboard = LocalClipboard.current
        val scope = rememberCoroutineScope()
        WhiteCard {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.setting_install_id_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(stringResource(R.string.setting_install_id_hint), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(installId, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
                OutlinedButton(onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Install ID", installId))) } }) {
                    Text(stringResource(R.string.setting_install_id_copy))
                }
            }
        }
    }

    @Composable
    private fun SwitchRow(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(hint, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
        }
    }

    @Composable
    private fun MaxScoreRow(maxOverPar: Int) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.setting_max_score_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(R.string.setting_max_score_value, maxOverPar), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(R.string.setting_max_score_hint), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = { viewModel.onMaxScoreOverParStep(-1) }, enabled = maxOverPar > Handicap.MIN_MAX_OVER_PAR) { Text("\u2212") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { viewModel.onMaxScoreOverParStep(1) }, enabled = maxOverPar < Handicap.MAX_MAX_OVER_PAR) { Text("+") }
        }
    }

    @Composable
    private fun Debug(state: SettingsViewState) {
        SectionTitle(stringResource(R.string.debug_section))
        WhiteCard {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.debug_log_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(stringResource(R.string.debug_log_hint), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = onOpenDebugLog) { Text(stringResource(R.string.debug_log_open)) }
            }
            WatchReportRow()
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(stringResource(R.string.setting_simulate_title), stringResource(R.string.setting_simulate_hint), state.simulateLocation, viewModel::onSimulateLocationChanged)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(stringResource(R.string.setting_keep_tiles_title), stringResource(R.string.setting_keep_tiles_hint), state.keepCourseTiles, viewModel::onKeepCourseTilesChanged)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.setting_sensitivity_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(stringResource(R.string.setting_sensitivity_hint, state.swingSensitivity), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { viewModel.onSwingSensitivityStep(-1) }, enabled = state.swingSensitivity > WatchSettings.MIN_SWING_SENSITIVITY) { Text("\u2212") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { viewModel.onSwingSensitivityStep(1) }, enabled = state.swingSensitivity < WatchSettings.MAX_SWING_SENSITIVITY) { Text("+") }
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(stringResource(R.string.setting_record_swings_title), stringResource(R.string.setting_record_swings_hint), state.recordSwingData, viewModel::onRecordSwingDataChanged)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(stringResource(R.string.setting_record_sensors_title), stringResource(R.string.setting_record_sensors_hint), state.recordAllSensors, viewModel::onRecordAllSensorsChanged)
        }
        SectionTitle(stringResource(R.string.tuning_section))
        WhiteCard {
            Text(stringResource(R.string.tuning_intro), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            TrackingTuning.Knob.entries.forEach { knob ->
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                TuningRow(knob, state.tuning)
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(stringResource(R.string.tuning_save_at_tee_title), stringResource(R.string.tuning_save_at_tee_hint), state.tuning.saveAtNextTee, onChange = { v -> viewModel.onTuningChanged { it.copy(saveAtNextTee = v) } })
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(stringResource(R.string.tuning_green_gps_title), stringResource(R.string.tuning_green_gps_hint), state.tuning.greenFromGps, onChange = { v -> viewModel.onTuningChanged { it.copy(greenFromGps = v) } })
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(stringResource(R.string.tuning_buzz_saved_title), stringResource(R.string.tuning_buzz_saved_hint), state.tuning.buzzWhenSaved, onChange = { v -> viewModel.onTuningChanged { it.copy(buzzWhenSaved = v) } })
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(stringResource(R.string.tuning_buzz_every_title), stringResource(R.string.tuning_buzz_every_hint), state.tuning.buzzOnEveryDetection, onChange = { v -> viewModel.onTuningChanged { it.copy(buzzOnEveryDetection = v) } })
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
                OutlinedButton(onClick = viewModel::onTuningReset, enabled = state.tuning != TrackingTuning()) { Text(stringResource(R.string.tuning_reset)) }
            }
        }
    }

    @Composable
    private fun TuningRow(knob: TrackingTuning.Knob, tuning: TrackingTuning) {
        val value = tuning.value(knob)
        val shown = if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)
        val default = TrackingTuning().value(knob)
        val shownDefault = if (default % 1.0 == 0.0) default.toInt().toString() else "%.1f".format(default)
        val (title, hint) = when (knob) {
            TrackingTuning.Knob.ConfirmSeconds -> R.string.tuning_confirm_title to R.string.tuning_confirm_hint
            TrackingTuning.Knob.ArriveAtTee -> R.string.tuning_tee_title to R.string.tuning_tee_hint
            TrackingTuning.Knob.RejectMove -> R.string.tuning_reject_title to R.string.tuning_reject_hint
            TrackingTuning.Knob.SettleSeconds -> R.string.tuning_settle_seconds_title to R.string.tuning_settle_seconds_hint
            TrackingTuning.Knob.SettleMeters -> R.string.tuning_settle_meters_title to R.string.tuning_settle_meters_hint
            TrackingTuning.Knob.GreenReach -> R.string.tuning_green_title to R.string.tuning_green_hint
            TrackingTuning.Knob.SwingCooldown -> R.string.tuning_cooldown_title to R.string.tuning_cooldown_hint
            TrackingTuning.Knob.SwingMin -> R.string.tuning_swing_min_title to R.string.tuning_swing_min_hint
            TrackingTuning.Knob.SwingMax -> R.string.tuning_swing_max_title to R.string.tuning_swing_max_hint
            TrackingTuning.Knob.SwingEndQuiet -> R.string.tuning_swing_end_title to R.string.tuning_swing_end_hint
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(R.string.tuning_value, shown, knob.unit, shownDefault, knob.unit), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(hint), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = { viewModel.onTuningStep(knob, -1) }, enabled = value > knob.min) { Text("\u2212") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { viewModel.onTuningStep(knob, 1) }, enabled = value < knob.max) { Text("+") }
        }
    }
}
