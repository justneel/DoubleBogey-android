package com.justneel.golfrangefinder.phone

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.sync.PhoneDataIngester
import com.justneel.golfrangefinder.phone.round.session.RoundSession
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
) : ViewModel() {
    /** True while a round is under way, so the Play button knows to resume it instead of finding a course. */
    val roundInProgress: StateFlow<Boolean> = session.state.map { it.round != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        viewModelScope.launch { ingester.ingestExisting() }
    }
}
