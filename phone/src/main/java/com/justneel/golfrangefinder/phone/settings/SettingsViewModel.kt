package com.justneel.golfrangefinder.phone.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.Async
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.phone.Uninitialized
import com.justneel.golfrangefinder.phone.data.server.ServerSettings
import com.justneel.golfrangefinder.phone.data.server.ServerSettingsRepository
import com.justneel.golfrangefinder.shared.api.GolfApiClient
import dagger.hilt.android.lifecycle.HiltViewModel
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsViewState(
    val baseUrl: String = "",
    val token: String = "",
    val loaded: Boolean = false,
    /** Progress of the last connection test. */
    val connection: Async<Unit> = Uninitialized,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: ServerSettingsRepository,
    private val http: HttpClient,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(SettingsViewState())
    val uiState: StateFlow<SettingsViewState> = uiStateFlow.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = repository.settings.first()
            uiStateFlow.update { it.copy(baseUrl = saved.baseUrl, token = saved.token, loaded = true) }
        }
    }

    fun onBaseUrlChanged(value: String) = uiStateFlow.update { it.copy(baseUrl = value, connection = Uninitialized) }

    fun onTokenChanged(value: String) = uiStateFlow.update { it.copy(token = value, connection = Uninitialized) }

    fun save() {
        val state = uiStateFlow.value
        viewModelScope.launch { repository.save(ServerSettings(state.baseUrl, state.token)) }
    }

    /** Saves the settings, then asks the server for a short list to check the address and token. */
    fun testConnection() {
        save()
        val state = uiStateFlow.value
        uiStateFlow.update { it.copy(connection = Loading()) }
        viewModelScope.launch {
            val result = runCatching { GolfApiClient(http, state.baseUrl, state.token).checkConnection() }
            uiStateFlow.update { it.copy(connection = result.fold({ Success(Unit) }, { e -> Fail(e) })) }
        }
    }
}
