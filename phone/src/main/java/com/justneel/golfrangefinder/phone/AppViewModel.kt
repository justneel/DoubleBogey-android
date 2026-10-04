package com.justneel.golfrangefinder.phone

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.sync.PhoneDataIngester
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Holds what the whole app needs. It picks up the watch's copy of the round that arrived while the app wasn't running. */
@HiltViewModel
class AppViewModel @Inject constructor(
    ingester: PhoneDataIngester,
) : ViewModel() {
    init {
        viewModelScope.launch { ingester.ingestExisting() }
    }
}
