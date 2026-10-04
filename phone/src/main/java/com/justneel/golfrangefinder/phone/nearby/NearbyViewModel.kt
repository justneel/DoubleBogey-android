package com.justneel.golfrangefinder.phone.nearby

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.Async
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.phone.Uninitialized
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.data.location.CurrentLocationProvider
import com.justneel.golfrangefinder.shared.api.CourseSummaryDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Why a search found nothing useful. */
class LocationUnavailableException : Exception("No location available")

data class NearbyViewState(
    val search: Async<List<CourseSummaryDto>> = Uninitialized,
    /** IDs of courses being downloaded, or already downloaded in this session. */
    val downloading: Set<Long> = emptySet(),
    val downloaded: Set<Long> = emptySet(),
    val downloadError: String? = null,
    /** The player tried to download a course the server has no map data for yet. */
    val courseNotMapped: Boolean = false,
    /** What the player typed in the search box. */
    val query: String = "",
)

@HiltViewModel
class NearbyViewModel @Inject constructor(
    private val courseRepository: CourseRepository,
    private val locationProvider: CurrentLocationProvider,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(NearbyViewState())
    val uiState: StateFlow<NearbyViewState> = uiStateFlow.asStateFlow()

    fun onQueryChanged(text: String) = uiStateFlow.update { it.copy(query = text) }

    /** Searches the server by name. An empty search goes back to courses near the phone. */
    fun searchByName() {
        val text = uiStateFlow.value.query.trim()
        if (text.isEmpty()) return search()
        uiStateFlow.update { it.copy(search = Loading(it.search())) }
        viewModelScope.launch {
            val result = runCatching { courseRepository.search(text) }
            uiStateFlow.update {
                it.copy(search = result.fold({ list -> Success(list) }, { error -> Fail(error, it.search()) }))
            }
        }
    }

    /** Searches around the phone's position. Call again after the user grants location permission. */
    fun search() {
        uiStateFlow.update { it.copy(search = Loading(it.search())) }
        viewModelScope.launch {
            val result = runCatching {
                val position = locationProvider.currentPosition() ?: throw LocationUnavailableException()
                courseRepository.findNearby(position)
            }
            uiStateFlow.update {
                it.copy(search = result.fold({ list -> Success(list) }, { error -> Fail(error, it.search()) }))
            }
        }
    }

    fun download(course: CourseSummaryDto) {
        if (!course.mapped) {
            // Nothing to download. Say so instead of asking the server.
            uiStateFlow.update { it.copy(courseNotMapped = true, downloadError = null) }
            return
        }
        uiStateFlow.update { it.copy(downloading = it.downloading + course.id, downloadError = null, courseNotMapped = false) }
        viewModelScope.launch {
            val result = runCatching { courseRepository.download(course.id) }
            val error = result.exceptionOrNull()
            uiStateFlow.update {
                it.copy(
                    downloading = it.downloading - course.id,
                    downloaded = if (result.isSuccess) it.downloaded + course.id else it.downloaded,
                    // The server can still say a course has no data, if the list was out of date.
                    courseNotMapped = (error as? com.justneel.golfrangefinder.shared.api.ApiException)?.isCourseNotMapped == true,
                    downloadError = error?.takeUnless { e -> (e as? com.justneel.golfrangefinder.shared.api.ApiException)?.isCourseNotMapped == true }
                        ?.let { e -> e.message ?: "Download failed" },
                )
            }
        }
    }
}
