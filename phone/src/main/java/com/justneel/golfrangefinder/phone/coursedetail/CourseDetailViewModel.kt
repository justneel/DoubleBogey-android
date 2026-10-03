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
import com.justneel.golfrangefinder.phone.sync.WatchSync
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
    /** Progress of sending the course to the watch. [Uninitialized] until the player taps Send. */
    val sendToWatch: Async<Unit> = Uninitialized,
)

@HiltViewModel
class CourseDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val courseRepository: CourseRepository,
    private val watchSync: WatchSync,
) : ViewModel() {

    // Type-safe navigation stores each route argument in the SavedStateHandle under its property name.
    private val courseId: Long = checkNotNull(savedStateHandle[CourseDetailRoute::courseId.name])

    private val uiStateFlow = MutableStateFlow(CourseDetailViewState())
    val uiState: StateFlow<CourseDetailViewState> = uiStateFlow.asStateFlow()

    init {
        load()
    }

    fun sendToWatch() {
        uiStateFlow.update { it.copy(sendToWatch = Loading()) }
        viewModelScope.launch {
            val result = runCatching {
                val course = courseRepository.get(courseId) ?: error("Course not found")
                watchSync.sendCourse(course)
                // The watch can play without imagery, so a course with none still sends.
                courseRepository.imagery(courseId)?.let { watchSync.sendImagery(courseId, it.jpeg, it.boundsJson) }
            }
            uiStateFlow.update {
                it.copy(sendToWatch = result.fold({ Success(Unit) }, { e -> Fail(e) }))
            }
        }
    }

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
