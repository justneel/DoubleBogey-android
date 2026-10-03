package com.justneel.golfrangefinder.phone.courses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.Async
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.phone.Uninitialized
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.CourseCoverage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CourseListItem(
    val osmId: Long,
    val name: String,
    val holeCount: Int,
    val holesWithGreen: Int,
    val isPlayable: Boolean,
)

data class CoursesViewState(
    val courses: Async<List<CourseListItem>> = Uninitialized,
) {
    val isLoading: Boolean get() = courses is Uninitialized || courses is Loading
}

@HiltViewModel
class CoursesViewModel @Inject constructor(
    private val courseRepository: CourseRepository,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(CoursesViewState())
    val uiState: StateFlow<CoursesViewState> = uiStateFlow.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        uiStateFlow.update { it.copy(courses = Loading(it.courses())) }
        viewModelScope.launch {
            val result = runCatching { courseRepository.savedCourses().map(::toListItem) }
            uiStateFlow.update {
                it.copy(courses = result.fold({ items -> Success(items) }, { error -> Fail(error, it.courses()) }))
            }
        }
    }

    fun delete(courseId: Long) {
        viewModelScope.launch {
            courseRepository.delete(courseId)
            refresh()
        }
    }

    private fun toListItem(course: Course): CourseListItem {
        val coverage = CourseCoverage.analyze(course)
        return CourseListItem(
            osmId = course.osmId,
            name = course.name ?: "Unnamed course",
            holeCount = course.holes.size,
            holesWithGreen = coverage.holesWithGreen,
            isPlayable = coverage.isPlayable,
        )
    }
}
