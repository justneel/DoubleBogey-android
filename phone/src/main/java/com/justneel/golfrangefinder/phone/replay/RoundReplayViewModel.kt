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
data class ReplayClub(val name: String, val shortName: String, val swingNames: Map<String, String> = emptyMap())

/** One hole of the round that can be replayed. */
data class ReplayHole(val hole: Hole, val score: HoleScore, val replay: HoleReplay)

data class RoundReplayViewState(
    val loading: Boolean = true,
    /** The round isn't saved, or its course can't be found. */
    val notFound: Boolean = false,
    val courseName: String? = null,
    val holes: List<ReplayHole> = emptyList(),
    /** Which of [holes] is on the map. */
    val holeIndex: Int = 0,
    /** Where the replay of the hole is: see [HoleReplay]. It runs on past the hole's length to hold the finished hole. */
    val progress: Double = 0.0,
    val playing: Boolean = false,
    /** Clubs by id, for the ones in the round. */
    val clubs: Map<String, ReplayClub> = emptyMap(),
    val imagery: HoleImagery? = null,
) {
    val current: ReplayHole? get() = holes.getOrNull(holeIndex)

    /** True once the last shot of the hole has landed, and the hole's score is on show. */
    val holeFinished: Boolean get() = current?.let { progress >= it.replay.length } ?: false

    val canGoToPrevious: Boolean get() = holeIndex > 0
    val canGoToNext: Boolean get() = holeIndex < holes.lastIndex

    fun club(id: String) = clubs[id] ?: ReplayClub(id, id)

    /** The club's name, and after it the swing's when the shot wasn't a full swing and the club still has that swing. */
    fun clubAndSwing(shot: Shot): String {
        val club = club(shot.clubId)
        return listOfNotNull(club.name, shot.swingId?.let { club.swingNames[it] }).joinToString(" · ")
    }
}

/** Plays a saved round back, hole by hole, shot by shot. */
@HiltViewModel
class RoundReplayViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val roundRepository: RoundRepository,
    private val courseRepository: CourseRepository,
    private val clubBagRepository: ClubBagRepository,
    private val imageryLoader: HoleImageryLoader,
    @ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {

    // Type-safe navigation stores each route argument in the SavedStateHandle under its property name.
    private val roundId: String = checkNotNull(savedStateHandle[ReplayRoute::roundId.name])

    private val uiStateFlow = MutableStateFlow(RoundReplayViewState())
    val uiState: StateFlow<RoundReplayViewState> = uiStateFlow.asStateFlow()

    private var courseId = 0L

    init {
        viewModelScope.launch {
            val loaded = runCatching { load() }.getOrNull()
            if (loaded == null) {
                uiStateFlow.update { it.copy(loading = false, notFound = true) }
            } else {
                uiStateFlow.value = loaded
                loadImagery()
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
            // The replay starts right away: that's what the player opened it for.
            playing = true,
        )
    }

    /** Names clubs from the bag, then from the standard clubs (a shot may use a club since removed from the bag). */
    private fun clubsOf(round: Round, bag: ClubBag): Map<String, ReplayClub> =
        round.allShots.map { it.clubId }.distinct().associateWith { id ->
            val club = bag.find(id) ?: ClubBag.Default.find(id)
            ReplayClub(club?.name ?: id, club?.shortName ?: id, club?.swings.orEmpty().associate { it.id to it.name })
        }

    /** Moves the replay on by [deltaMs] of real time. The screen calls it for each frame while [RoundReplayViewState.playing]. */
    fun onTick(deltaMs: Long) {
        uiStateFlow.update { state ->
            val current = state.current ?: return@update state
            if (!state.playing) return@update state
            val progress = state.progress + deltaMs / 1000.0 / SECONDS_PER_SHOT
            if (progress < current.replay.length + FINISHED_HOLD_SHOTS) return@update state.copy(progress = progress)
            // The hole has been on show long enough: on to the next one, or stop at the end of the round.
            if (state.canGoToNext) state.copy(holeIndex = state.holeIndex + 1, progress = 0.0) else state.copy(progress = current.replay.length, playing = false)
        }
        loadImageryIfChanged()
    }

    fun onPlayPause() {
        uiStateFlow.update { state ->
            val last = state.current ?: return@update state
            // Playing from the end of the round starts it again.
            if (!state.playing && !state.canGoToNext && state.progress >= last.replay.length) {
                state.copy(holeIndex = 0, progress = 0.0, playing = true)
            } else {
                state.copy(playing = !state.playing)
            }
        }
        loadImageryIfChanged()
    }

    /** Jumps to [progress] of the hole on the map, for the slider. */
    fun onSeek(progress: Double) {
        uiStateFlow.update { state ->
            val length = state.current?.replay?.length ?: return@update state
            state.copy(progress = progress.coerceIn(0.0, length))
        }
    }

    fun onHoleSelected(index: Int) {
        uiStateFlow.update { if (index in it.holes.indices) it.copy(holeIndex = index, progress = 0.0) else it }
        loadImageryIfChanged()
    }

    fun onPreviousHole() = onHoleSelected(uiStateFlow.value.holeIndex - 1)

    fun onNextHole() = onHoleSelected(uiStateFlow.value.holeIndex + 1)

    private var imageryFor: Int? = null

    private fun loadImagery() {
        val index = uiStateFlow.value.holeIndex
        val hole = uiStateFlow.value.current ?: return
        imageryFor = index
        uiStateFlow.update { it.copy(imagery = null) }
        viewModelScope.launch {
            val image = runCatching { imageryLoader.downloadHole(courseId, hole.hole.ref) }.getOrNull()
            if (imageryFor == index) uiStateFlow.update { it.copy(imagery = image) }
        }
    }

    private fun loadImageryIfChanged() {
        if (imageryFor != uiStateFlow.value.holeIndex && !uiStateFlow.value.loading) loadImagery()
    }

    override fun onCleared() = releaseImagery()

    internal fun releaseImagery() {
        // The tiles were downloaded for this replay only. Nothing waits on this, since the view model is gone.
        if (courseId != 0L) applicationScope.launch { runCatching { imageryLoader.discardDownloads(courseId) } }
    }

    companion object {
        /** How long each shot takes to play: the flight of the ball, then a pause where it landed. */
        const val SECONDS_PER_SHOT = 2.4

        /** How long a finished hole stays on show before the replay moves on, in shots' worth of time. */
        const val FINISHED_HOLD_SHOTS = 1.2
    }
}
