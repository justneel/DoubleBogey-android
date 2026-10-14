package com.justneel.golfrangefinder.phone.replay

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.phone.ReplayRoute
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.data.course.HoleImageryLoader
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.phone.di.ApplicationScope
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.model.Hole
import com.justneel.golfrangefinder.shared.round.HoleReplay
import com.justneel.golfrangefinder.shared.round.HoleScore
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.Shot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A club as the replay names it: in full on the card and short on the map. */
data class ReplayClub(val name: String, val shortName: String)

/** One hole of the round that can be shown. */
data class ReplayHole(val hole: Hole, val score: HoleScore, val replay: HoleReplay)

data class RoundReplayViewState(
    val loading: Boolean = true,
    /** The round isn't saved, or its course can't be found. */
    val notFound: Boolean = false,
    val courseName: String? = null,
    val holes: List<ReplayHole> = emptyList(),
    /** Which of [holes] is on the map. */
    val holeIndex: Int = 0,
    /** Clubs by id, for the ones in the round. */
    val clubs: Map<String, ReplayClub> = emptyMap(),
    val imagery: HoleImagery? = null,
    /** True when the player rates their hits, so the dot at each shot is green or red. Otherwise every shot's dot is yellow. */
    val rateHits: Boolean = true,
    /** True while the next hole's picture is on its way. The hole on show stays until it arrives. */
    val changingHole: Boolean = false,
) {
    val current: ReplayHole? get() = holes.getOrNull(holeIndex)

    val canGoToPrevious: Boolean get() = holeIndex > 0
    val canGoToNext: Boolean get() = holeIndex < holes.lastIndex

    fun club(id: String) = clubs[id] ?: ReplayClub(id, id)
}

/** Shows a saved round hole by hole, with every shot of a hole on the map at once. */
@HiltViewModel
class RoundReplayViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val roundRepository: RoundRepository,
    private val courseRepository: CourseRepository,
    private val clubBagRepository: ClubBagRepository,
    private val imageryLoader: HoleImageryLoader,
    private val appSettings: AppSettingsRepository,
    @ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {

    // Type-safe navigation stores each route argument in the SavedStateHandle under its property name.
    private val roundId: String = checkNotNull(savedStateHandle[ReplayRoute::roundId.name])

    private val uiStateFlow = MutableStateFlow(RoundReplayViewState())
    val uiState: StateFlow<RoundReplayViewState> = uiStateFlow.asStateFlow()

    private val startHoleRef: Int? = savedStateHandle[ReplayRoute::holeRef.name]

    private var courseId = 0L

    init {
        viewModelScope.launch {
            val loaded = runCatching { load() }.getOrNull()
            if (loaded == null) {
                uiStateFlow.update { it.copy(loading = false, notFound = true) }
            } else {
                val rateHits = runCatching { appSettings.settings.first().rateHits }.getOrDefault(true)
                uiStateFlow.value = loaded.copy(holeIndex = loaded.holes.indexOfFirst { it.hole.ref == startHoleRef }.coerceAtLeast(0), rateHits = rateHits)
                loadFirstImagery()
            }
        }
    }

    private suspend fun load(): RoundReplayViewState? {
        val round = roundRepository.get(roundId) ?: return null
        // The phone keeps only the courses played lately, so an older round may need its course again.
        val course = courseRepository.get(round.courseId) ?: courseRepository.download(round.courseId)
        val bag = runCatching { clubBagRepository.bag.first() }.getOrDefault(ClubBag.Default)
        courseId = round.courseId
        val holes = round.holes.sortedBy { it.holeRef }.mapNotNull { score ->
            val hole = course.holes.firstOrNull { it.ref == score.holeRef } ?: return@mapNotNull null
            ReplayHole(hole, score, HoleReplay.of(hole, score))
        }
        if (holes.isEmpty()) return null
        return RoundReplayViewState(
            loading = false,
            courseName = round.courseName,
            holes = holes,
            clubs = clubsOf(round, bag),
        )
    }

    /** Names clubs from the bag, then from the standard clubs (a shot may use a club since removed from the bag). */
    private fun clubsOf(round: Round, bag: ClubBag): Map<String, ReplayClub> =
        round.allShots.map { it.clubId }.distinct().associateWith { id ->
            val club = bag.find(id) ?: ClubBag.Default.find(id)
            ReplayClub(club?.name ?: id, club?.shortName ?: id)
        }

    /**
     * Moves to the hole at [index]. The hole on show stays until the new one's picture has arrived, so the screen can
     * change from one hole to the next in one go. A picture that can't be fetched leaves the hole drawn from its shapes.
     */
    fun onHoleSelected(index: Int) {
        val state = uiStateFlow.value
        if (index !in state.holes.indices || index == state.holeIndex || state.changingHole) return
        uiStateFlow.update { it.copy(changingHole = true) }
        viewModelScope.launch {
            val image = fetch(index)
            uiStateFlow.update { it.copy(holeIndex = index, imagery = image, changingHole = false) }
            prefetchNeighbors(index)
        }
    }

    fun onPreviousHole() = onHoleSelected(uiStateFlow.value.holeIndex - 1)

    fun onNextHole() = onHoleSelected(uiStateFlow.value.holeIndex + 1)

    /** The first hole shows from its shapes at once, and its picture is drawn over them when it arrives. */
    private fun loadFirstImagery() {
        val index = uiStateFlow.value.holeIndex
        viewModelScope.launch {
            val image = fetch(index)
            uiStateFlow.update { if (it.holeIndex == index) it.copy(imagery = image) else it }
            prefetchNeighbors(index)
        }
    }

    private suspend fun fetch(index: Int): HoleImagery? {
        val hole = uiStateFlow.value.holes.getOrNull(index) ?: return null
        return runCatching { imageryLoader.downloadHole(courseId, hole.hole.ref) }.getOrNull()
    }

    /** Fetches the pictures of the holes either side, so moving to one doesn't wait. The loader keeps them. */
    private fun prefetchNeighbors(index: Int) {
        viewModelScope.launch {
            listOf(index + 1, index - 1).forEach { fetch(it) }
        }
    }

    override fun onCleared() = releaseImagery()

    internal fun releaseImagery() {
        // The tiles were downloaded for this replay only. Nothing waits on this, since the view model is gone.
        if (courseId != 0L) applicationScope.launch { runCatching { imageryLoader.discardDownloads(courseId) } }
    }
}