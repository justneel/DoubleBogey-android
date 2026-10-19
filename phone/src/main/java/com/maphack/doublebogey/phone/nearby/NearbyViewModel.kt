package com.maphack.doublebogey.phone.nearby

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maphack.doublebogey.phone.Async
import com.maphack.doublebogey.phone.Fail
import com.maphack.doublebogey.phone.Loading
import com.maphack.doublebogey.phone.Success
import com.maphack.doublebogey.phone.Uninitialized
import com.maphack.doublebogey.phone.data.course.CourseRepository
import com.maphack.doublebogey.phone.data.location.CurrentLocationProvider
import com.maphack.doublebogey.phone.data.network.NetworkMonitor
import com.maphack.doublebogey.phone.round.session.CourseRoundStarter
import com.maphack.doublebogey.phone.round.session.RoundInProgressException
import com.maphack.doublebogey.shared.api.ApiException
import com.maphack.doublebogey.shared.api.CourseSummaryDto
import com.maphack.doublebogey.shared.scorecard.Tee
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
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
    /** Starting the round failed because the network or the server couldn't be reached. */
    val downloadNetworkError: Boolean = false,
    /** False while the phone has no internet connection. */
    val online: Boolean = true,
    /** The player tried to download a course the server has no map data for yet. */
    val courseNotMapped: Boolean = false,
    /** The server turned this version of the app away, so nothing will download until the player updates it. */
    val updateRequired: Boolean = false,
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
    private val networkMonitor: NetworkMonitor,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(NearbyViewState())
    val uiState: StateFlow<NearbyViewState> = uiStateFlow.asStateFlow()

    /** The search in progress. Starting another one cancels it, so an old answer never replaces a newer one. */
    private var searchJob: Job? = null

    /** The text of the search in progress, or null for courses near the phone. */
    private var lastName: String? = null

    init {
        viewModelScope.launch {
            var wasOnline = true
            networkMonitor.online.collect { online ->
                uiStateFlow.update { it.copy(online = online) }
                // When the network comes back, try again at once instead of waiting for the next timed retry.
                val failure = (uiStateFlow.value.search as? Fail)?.error
                if (online && !wasOnline && failure != null && isRetryable(failure)) startSearch(lastName)
                wasOnline = online
            }
        }
    }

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
                startSearch(trimmed, TYPING_PAUSE_MS)
            }
        }
    }

    /** Searches the server by name. An empty search goes back to courses near the phone. */
    fun searchByName() {
        val text = uiStateFlow.value.query.trim()
        startSearch(text.ifEmpty { null })
    }

    /**
     * Runs a search, by name or (with a null [name]) around the phone. If it fails for a reason that can pass, such as
     * no network or a server error, it tries again after a growing pause, up to [MAX_RETRIES] times.
     */
    private fun startSearch(name: String?, pauseMs: Long = 0) {
        searchJob?.cancel()
        lastName = name
        searchJob = viewModelScope.launch {
            delay(pauseMs)
            var attempt = 0
            while (true) {
                // A retry keeps the error on screen until it has an answer, so the message doesn't flicker.
                if (attempt == 0) uiStateFlow.update { it.copy(search = Loading(it.search())) }
                val result = catching {
                    if (name != null) {
                        courseRepository.search(name)
                    } else {
                        val position = locationProvider.currentPosition() ?: throw LocationUnavailableException()
                        courseRepository.findNearby(position)
                    }
                }
                uiStateFlow.update {
                    it.copy(
                        search = result.fold({ list -> Success(list.filter { !it.name.isNullOrBlank() && !it.closed }) }, { error -> Fail(error, it.search()) }),
                        updateRequired = (result.exceptionOrNull() as? ApiException)?.isUpdateRequired == true,
                    )
                }
                val error = result.exceptionOrNull() ?: return@launch
                if (!isRetryable(error) || attempt >= MAX_RETRIES) return@launch
                delay(minOf(RETRY_BASE_MS shl attempt, RETRY_MAX_MS))
                attempt++
            }
        }
    }

    /** A missing location or a refused token won't fix itself. A lost network or a server error might. */
    private fun isRetryable(error: Throwable): Boolean = when (error) {
        is LocationUnavailableException -> false
        is ApiException -> error.status >= 500
        else -> true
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
    fun search() = startSearch(null)

    /** Downloads the course if the phone doesn't have it, then starts a round on it. */
    fun onCourseSelected(course: CourseSummaryDto) {
        if (uiStateFlow.value.starting != null) return
        if (!course.mapped) {
            // Nothing to download. Say so instead of asking the server.
            uiStateFlow.update { it.copy(courseNotMapped = true, downloadError = null, roundInProgress = false) }
            return
        }
        uiStateFlow.update { it.copy(starting = course.id, downloadError = null, downloadNetworkError = false, courseNotMapped = false, roundInProgress = false) }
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
        val notMapped = (error as? ApiException)?.isCourseNotMapped == true
        val updateRequired = (error as? ApiException)?.isUpdateRequired == true
        val network = error != null && !notMapped && error !is RoundInProgressException && (error is IOException || !uiStateFlow.value.online || (error is ApiException && error.status >= 500))
        uiStateFlow.update {
            it.copy(
                starting = null,
                roundStarted = result.isSuccess,
                roundInProgress = error is RoundInProgressException,
                // The server can still say a course has no data, if the list was out of date.
                courseNotMapped = notMapped,
                updateRequired = updateRequired,
                downloadNetworkError = network,
                downloadError = error?.takeUnless { e -> notMapped || updateRequired || network || e is RoundInProgressException }?.let { e -> e.message ?: "Couldn't start the round" },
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

        /** Automatic retries of a failed search, with pauses of 3 s, 6 s, 12 s, then 30 s. */
        const val MAX_RETRIES = 8
        const val RETRY_BASE_MS = 3_000L
        const val RETRY_MAX_MS = 30_000L
    }
}
