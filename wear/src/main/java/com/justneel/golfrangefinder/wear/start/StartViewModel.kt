package com.justneel.golfrangefinder.wear.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.wear.data.course.CourseRepository
import com.justneel.golfrangefinder.wear.data.course.CourseSummary
import com.justneel.golfrangefinder.wear.round.session.RoundSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StartViewState(
    val loading: Boolean = true,
    val course: CourseSummary? = null,
    val startingHole: Int = 1,
    /** True when a round is in progress on this watch, so the player can continue it. */
    val canResume: Boolean = false,
) {
    val canStart: Boolean get() = course != null
}

@HiltViewModel
class StartViewModel @Inject constructor(
    private val courseRepository: CourseRepository,
    private val roundSession: RoundSession,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(StartViewState())
    val uiState: StateFlow<StartViewState> = uiStateFlow.asStateFlow()

    init {
        viewModelScope.launch {
            // The watch has one course for now. The phone will choose the course later.
            val course = courseRepository.courses().firstOrNull()
            val canResume = roundSession.hasRoundInProgress()
            uiStateFlow.update { it.copy(loading = false, course = course, canResume = canResume) }
        }
    }

    fun onStartingHoleChanged(delta: Int) {
        val holeCount = uiStateFlow.value.course?.holeCount ?: return
        uiStateFlow.update {
            // Wrap around, so 1 - 1 is the last hole.
            it.copy(startingHole = (it.startingHole - 1 + delta + holeCount) % holeCount + 1)
        }
    }
}
