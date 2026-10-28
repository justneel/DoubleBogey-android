package com.maphack.doublebogey.phone

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maphack.doublebogey.phone.sync.PhoneDataIngester
import com.maphack.doublebogey.phone.sync.WindFeed
import com.maphack.doublebogey.phone.round.session.RoundSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Holds what the whole app needs. It picks up the watch's copy of the round that arrived while the app wasn't running. */
@HiltViewModel
class AppViewModel @Inject constructor(
    ingester: PhoneDataIngester,
    session: RoundSession,
    // Injected so it starts with the app and keeps the watch told the wind during a round, whichever screen is open.
    @Suppress("UNUSED_PARAMETER") windFeed: WindFeed,
) : ViewModel() {
    /** True while a round is under way, so the Play button knows to resume it instead of finding a course. */
    val roundInProgress: StateFlow<Boolean> = session.state.map { it.round != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        viewModelScope.launch { ingester.ingestExisting() }
    }
}
