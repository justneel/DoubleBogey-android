package com.justneel.golfrangefinder.phone.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.phone.ui.SectionTitle
import com.justneel.golfrangefinder.phone.ui.WhiteCard
import com.justneel.golfrangefinder.shared.api.ApiException

/** The app's settings: the watch, how shots are recorded, and, in debug builds, where the server is. */
class SettingsUI(private val viewModel: SettingsViewModel, private val onOpenDebugLog: () -> Unit = {}) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: SettingsViewState) {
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
                SwitchRow(stringResource(R.string.setting_rate_title), stringResource(R.string.setting_rate_hint), state.rateHits, viewModel::onRateHitsChanged)
            }
            if (state.showDebug) Debug(state)
        }
    }

    @Composable
    private fun SwitchRow(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(hint, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onChange)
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
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(stringResource(R.string.setting_simulate_title), stringResource(R.string.setting_simulate_hint), state.simulateLocation, viewModel::onSimulateLocationChanged)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(stringResource(R.string.setting_keep_tiles_title), stringResource(R.string.setting_keep_tiles_hint), state.keepCourseTiles, viewModel::onKeepCourseTilesChanged)
        }
        WhiteCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.server_explainer), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                OutlinedTextField(
                    value = state.baseUrl,
                    onValueChange = viewModel::onBaseUrlChanged,
                    label = { Text(stringResource(R.string.server_address)) },
                    placeholder = { Text(stringResource(R.string.server_address_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.token,
                    onValueChange = viewModel::onTokenChanged,
                    label = { Text(stringResource(R.string.api_token)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = viewModel::save) { Text(stringResource(R.string.save)) }
                    OutlinedButton(onClick = viewModel::testConnection, enabled = state.connection !is Loading) {
                        Text(stringResource(R.string.test_connection))
                    }
                }
                when (val connection = state.connection) {
                    is Loading -> CircularProgressIndicator()
                    is Success -> Text(stringResource(R.string.connection_ok), color = MaterialTheme.colorScheme.primary)
                    is Fail -> Text(
                        stringResource(if (connection.error is ApiException && (connection.error as ApiException).status == 401) R.string.server_wrong_token else R.string.server_unreachable),
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> Unit
                }
            }
        }
    }
}
