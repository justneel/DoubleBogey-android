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
import com.justneel.golfrangefinder.phone.round.session.CourseRoundStarter
import com.justneel.golfrangefinder.phone.round.session.RoundInProgressException
import com.justneel.golfrangefinder.shared.api.CourseSummaryDto
import com.justneel.golfrangefinder.shared.scorecard.Tee
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    /** The course being set up for a round, or null. */
    val starting: Long? = null,
    /** True once the round has started, so the screen can move on to it. */
    val roundStarted: Boolean = false,
    val roundInProgress: Boolean = false,
    val downloadError: String? = null,
    /** The player tried to download a course the server has no map data for yet. */
    val courseNotMapped: Boolean = false,
    /** What the player typed in the search box. */
    val query: String = "",
    /** The course whose tee the player is choosing before the round starts, or null. */
    val teeChoice: TeeChoice? = null,
)

/** The tees of a course, for the player to choose where to start. */
data class TeeChoice(val courseId: Long, val courseName: String, val tees: List<Tee>)

@HiltViewModel
class NearbyViewModel @Inject constructor(
    private val courseRepository: CourseRepository,
    private val locationProvider: CurrentLocationProvider,
    private val roundStarter: CourseRoundStarter,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(NearbyViewState())
    val uiState: StateFlow<NearbyViewState> = uiStateFlow.asStateFlow()

    /** The search in progress. Starting another one cancels it, so an old answer never replaces a newer one. */
    private var searchJob: Job? = null

    /**
     * Keeps the search box. Once there are [MIN_LETTERS] letters, it searches by name after a short pause, so the
     * player doesn't have to press the search button. Clearing the box goes back to courses near the phone.
     */
    fun onQueryChanged(text: String) {
        uiStateFlow.update { it.copy(query = text) }
        val trimmed = text.trim()
        when {
            trimmed.isEmpty() -> search()
            trimmed.length >= MIN_LETTERS -> {
                searchJob?.cancel()
                searchJob = viewModelScope.launch {
                    delay(TYPING_PAUSE_MS)
                    runNameSearch(trimmed)
                }
            }
        }
    }

    /** Searches the server by name. An empty search goes back to courses near the phone. */
    fun searchByName() {
        val text = uiStateFlow.value.query.trim()
        if (text.isEmpty()) return search()
        searchJob?.cancel()
        searchJob = viewModelScope.launch { runNameSearch(text) }
    }

    private suspend fun runNameSearch(text: String) {
        uiStateFlow.update { it.copy(search = Loading(it.search())) }
        val result = catching { courseRepository.search(text) }
        uiStateFlow.update {
            it.copy(search = result.fold({ list -> Success(list) }, { error -> Fail(error, it.search()) }))
        }
    }

    /** Like [runCatching], but a cancelled search stays cancelled instead of showing up as a failure. */
    private suspend fun <T> catching(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    /** Searches around the phone's position. Call again after the user grants location permission. */
    fun search() {
        searchJob?.cancel()
        uiStateFlow.update { it.copy(search = Loading(it.search())) }
        searchJob = viewModelScope.launch {
            val result = catching {
                val position = locationProvider.currentPosition() ?: throw LocationUnavailableException()
                courseRepository.findNearby(position)
            }
            uiStateFlow.update {
                it.copy(search = result.fold({ list -> Success(list) }, { error -> Fail(error, it.search()) }))
            }
        }
    }

    /** Downloads the course if the phone doesn't have it, then starts a round on it. */
    fun onCourseSelected(course: CourseSummaryDto) {
        if (uiStateFlow.value.starting != null) return
        if (!course.mapped) {
            // Nothing to download. Say so instead of asking the server.
            uiStateFlow.update { it.copy(courseNotMapped = true, downloadError = null, roundInProgress = false) }
            return
        }
        uiStateFlow.update { it.copy(starting = course.id, downloadError = null, courseNotMapped = false, roundInProgress = false) }
        viewModelScope.launch {
            // A course with more than one tee asks which to play from. With one or none there's nothing to choose.
            val tees = runCatching { roundStarter.tees(course.id) }
            if (tees.getOrNull().orEmpty().size >= 2) {
                uiStateFlow.update { it.copy(starting = null, teeChoice = TeeChoice(course.id, course.name.orEmpty(), tees.getOrThrow())) }
                return@launch
            }
            finishStarting(tees.exceptionOrNull()) { roundStarter.start(course.id) }
        }
    }

    /** Starts the round from the tee the player chose. */
    fun onTeeSelected(teeId: String) {
        val choice = uiStateFlow.value.teeChoice ?: return
        uiStateFlow.update { it.copy(teeChoice = null, starting = choice.courseId) }
        viewModelScope.launch { finishStarting(null) { roundStarter.start(choice.courseId, teeId) } }
    }

    fun onTeeChoiceDismissed() = uiStateFlow.update { it.copy(teeChoice = null) }

    /** Runs [start] unless [earlier] already failed, and shows how it went. */
    private suspend fun finishStarting(earlier: Throwable?, start: suspend () -> Unit) {
        val result = if (earlier != null) Result.failure(earlier) else runCatching { start() }
        val error = result.exceptionOrNull()
        val notMapped = (error as? com.justneel.golfrangefinder.shared.api.ApiException)?.isCourseNotMapped == true
        uiStateFlow.update {
            it.copy(
                starting = null,
                roundStarted = result.isSuccess,
                roundInProgress = error is RoundInProgressException,
                // The server can still say a course has no data, if the list was out of date.
                courseNotMapped = notMapped,
                downloadError = error?.takeUnless { e -> notMapped || e is RoundInProgressException }?.let { e -> e.message ?: "Couldn't start the round" },
            )
        }
    }

    /** Called once the screen has moved on to the round. */
    fun onRoundStartHandled() = uiStateFlow.update { it.copy(roundStarted = false) }

    private companion object {
        /** Fewer letters match too many courses to be worth a request. */
        const val MIN_LETTERS = 3

        /** How long the player has to stop typing before the search starts. */
        const val TYPING_PAUSE_MS = 300L
    }
}
