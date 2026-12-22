package com.maphack.doublebogey.wear

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maphack.doublebogey.shared.flags.AppKind
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import com.maphack.doublebogey.wear.update.UpdateRequiredViewState
import com.maphack.doublebogey.wear.round.session.RoundSession
import com.maphack.doublebogey.wear.sync.WatchDataIngester
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Holds what the whole app needs. It picks up what the phone sent while the app wasn't running, and it says whether
 * a round is under way, so the app can open the round screen when the phone starts one.
 */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val session: RoundSession,
    private val ingester: WatchDataIngester,
    settings: WatchSettingsRepository,
) : ViewModel() {

    val hasRound: StateFlow<Boolean> = session.state
        .map { it.round != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), session.state.value.round != null)

    private val readyFlow = MutableStateFlow(false)

    /**
     * True once the app has looked for a round: the one saved on the watch, then what the phone sent. Until then
     * the "start a round on the phone" screen would flash up for a round that's about to open, so it waits. It
     * waits no longer than [LOOK_FOR_ROUND_MS], in case the Data Layer is slow.
     */
    val ready: StateFlow<Boolean> = readyFlow.asStateFlow()

    /** Set when the server says this version of the watch app is too old to use. The phone sends the rules with the settings. */
    val updateRequired: StateFlow<UpdateRequiredViewState?> = settings.settings
        .map { s ->
            s.flags.rules.takeIf { it.updateRequired(AppKind.Watch, BuildConfig.VERSION_CODE) }?.let { UpdateRequiredViewState(it.updateMessage) }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The phone's setting. When it's on, the watch also asks for the permissions the sensors need. */
    val recordExercise: StateFlow<Boolean> = settings.settings
        .map { it.recordExercise }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch {
            // A round saved on the watch comes back first. The phone's copy, which may say the round has ended, is then
            // merged into it. In the other order, a round the phone already ended would be started again.
            session.resume()
            ingester.ingestExisting()
            readyFlow.value = true
        }
        viewModelScope.launch {
            delay(LOOK_FOR_ROUND_MS)
            readyFlow.value = true
        }
    }

    /** Called when the phone opens the app while it's running. The round and the course it sent may be waiting on the Data Layer. */
    fun onOpenedByPhone() {
        viewModelScope.launch { ingester.ingestExisting() }
    }

    /** Called when the app is on screen. */
    fun onAppVisible() = session.ensureTracking()

    /** Called after the player answers the permission request. Location and the shortcut need the permissions. */
    fun onPermissionsAnswered() = session.restartTracking()

    private companion object {
        const val LOOK_FOR_ROUND_MS = 3_000L
    }
}
