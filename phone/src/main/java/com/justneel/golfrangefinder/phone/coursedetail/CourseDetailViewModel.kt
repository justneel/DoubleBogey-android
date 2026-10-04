package com.justneel.golfrangefinder.phone.coursedetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.Async
import com.justneel.golfrangefinder.phone.CourseDetailRoute
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.phone.Uninitialized
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.round.session.RoundSession
import com.justneel.golfrangefinder.shared.model.CourseCoverage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class HoleRow(
    val ref: Int,
    val yards: Int,
    val hasGreen: Boolean,
    val hasPin: Boolean,
    val hasFairway: Boolean,
    val bunkers: Int,
    val water: Int,
    val bends: Int,
)

data class CourseDetail(
    val name: String,
    val holes: List<HoleRow>,
    val coverage: CourseCoverage,
)

data class CourseDetailViewState(
    val detail: Async<CourseDetail> = Uninitialized,
    /** The hole the round starts on. */
    val startingHole: Int = 1,
    /** Progress of starting the round. [Uninitialized] until the player taps Start round. */
    val startRound: Async<Unit> = Uninitialized,
)

@HiltViewModel
class CourseDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val courseRepository: CourseRepository,
    private val roundSession: RoundSession,
) : ViewModel() {

    // Type-safe navigation stores each route argument in the SavedStateHandle under its property name.
    private val courseId: Long = checkNotNull(savedStateHandle[CourseDetailRoute::courseId.name])

    private val uiStateFlow = MutableStateFlow(CourseDetailViewState())
    val uiState: StateFlow<CourseDetailViewState> = uiStateFlow.asStateFlow()

    init {
        load()
    }

    /** Moves the starting hole by [delta] holes, wrapping around the course's holes. */
    fun onStartingHoleChanged(delta: Int) {
        val refs = uiStateFlow.value.detail()?.holes?.map { it.ref }?.sorted().orEmpty()
        if (refs.isEmpty()) return
        uiStateFlow.update {
            val index = refs.indexOf(it.startingHole).coerceAtLeast(0)
            it.copy(startingHole = refs[(index + delta).mod(refs.size)])
        }
    }

    /**
     * Starts a round. The round session sends the course, the bag, and the round to the watch. The round starts even
     * if the watch can't be reached, and the round screen says whether it's connected.
     */
    fun startRound() {
        uiStateFlow.update { it.copy(startRound = Loading()) }
        viewModelScope.launch {
            val result = runCatching { roundSession.start(courseId, uiStateFlow.value.startingHole) }
            uiStateFlow.update { it.copy(startRound = result.fold({ Success(Unit) }, { e -> Fail(e) })) }
        }
    }

    /** Called once the screen has moved on to the round. */
    fun onRoundStartHandled() = uiStateFlow.update { it.copy(startRound = Uninitialized) }

    fun load() {
        uiStateFlow.update { it.copy(detail = Loading(it.detail())) }
        viewModelScope.launch {
            val result = runCatching {
                val course = courseRepository.get(courseId) ?: error("Course not found")
                CourseDetail(
                    name = course.name ?: "Unnamed course",
                    holes = course.holes.map {
                        HoleRow(
                            ref = it.ref,
                            yards = it.lengthYards.roundToInt(),
                            hasGreen = it.green != null,
                            hasPin = it.pin != null,
                            hasFairway = it.fairways.isNotEmpty(),
                            bunkers = it.bunkers.size,
                            water = it.water.size,
                            bends = it.doglegs().size,
                        )
                    },
                    coverage = CourseCoverage.analyze(course),
                )
            }
            uiStateFlow.update {
                it.copy(detail = result.fold({ d -> Success(d) }, { e -> Fail(e, it.detail()) }))
            }
        }
    }
}
