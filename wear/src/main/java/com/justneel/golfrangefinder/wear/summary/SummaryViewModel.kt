package com.justneel.golfrangefinder.wear.summary

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.wear.Routes
import com.justneel.golfrangefinder.wear.data.round.RoundRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SummaryViewState(
    val loading: Boolean = true,
    val round: Round? = null,
)

@HiltViewModel
class SummaryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    roundRepository: RoundRepository,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(SummaryViewState())
    val uiState: StateFlow<SummaryViewState> = uiStateFlow.asStateFlow()

    init {
        val roundId: String = checkNotNull(savedStateHandle[Routes.ARG_ROUND_ID])
        viewModelScope.launch {
            val round = roundRepository.get(roundId)
            uiStateFlow.update { it.copy(loading = false, round = round) }
        }
    }
}
