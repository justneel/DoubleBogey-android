package com.justneel.golfrangefinder.wear.round.session

import android.content.Context
import com.justneel.golfrangefinder.shared.geo.Geo
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.geo.PositionHistory
import com.justneel.golfrangefinder.shared.round.HolePhase
import com.justneel.golfrangefinder.shared.round.RoundEngine
import com.justneel.golfrangefinder.shared.round.RoundState
import com.justneel.golfrangefinder.shared.round.ShotRating
import com.justneel.golfrangefinder.wear.data.course.CourseRepository
import com.justneel.golfrangefinder.wear.data.location.LocationSource
import com.justneel.golfrangefinder.wear.data.round.InProgressRoundStore
import com.justneel.golfrangefinder.wear.data.round.RoundRepository
import com.justneel.golfrangefinder.wear.data.swing.SwingSource
import com.justneel.golfrangefinder.wear.di.ApplicationScope
import com.justneel.golfrangefinder.wear.haptics.Haptics
import com.justneel.golfrangefinder.wear.service.RoundTrackingService
import com.justneel.golfrangefinder.wear.sync.PhoneSync
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** What the session knows, for screens to show. */
data class SessionState(
    val round: RoundState? = null,
    val loading: Boolean = false,
    val error: String? = null,
    /** Set when the round has been saved. */
    val finishedRoundId: String? = null,
    val hasGpsFix: Boolean = false,
    /** How accurate the latest GPS fix is, in meters. */
    val accuracyMeters: Float? = null,
)

/**
 * The round in progress. It lives as long as the app process, not as long as a screen, so a round keeps
 * tracking GPS and swings while the screen is off. While a round is active, a foreground service keeps
 * the process alive. The round is saved after every change, so it also survives the process being killed.
 */
@Singleton
class RoundSession @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val scope: CoroutineScope,
    private val courseRepository: CourseRepository,
    private val roundRepository: RoundRepository,
    private val inProgressStore: InProgressRoundStore,
    private val locationSource: LocationSource,
    private val swingSource: SwingSource,
    private val haptics: Haptics,
    private val phoneSync: PhoneSync,
) {
    private val stateFlow = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = stateFlow.asStateFlow()

    private val positionHistory = PositionHistory()
    private var sensorJobs = emptyList<Job>()

    /** Starts a new round. Replaces any round already in progress. */
    fun start(courseId: Long, startingHole: Int) {
        stopSensors()
        stateFlow.value = SessionState(loading = true)
        scope.launch {
            val course = courseRepository.course(courseId)
            if (course == null || course.holes.isEmpty()) {
                stateFlow.value = SessionState(error = "Course not found")
                return@launch
            }
            val round = RoundEngine.start(course, startingHole, UUID.randomUUID().toString(), System.currentTimeMillis())
            begin(round)
        }
    }

    /** Continues the round saved on this watch. Returns false if there isn't one. */
    suspend fun resume(): Boolean {
        if (stateFlow.value.round != null) return true
        val snapshot = inProgressStore.load() ?: return false
        val course = courseRepository.course(snapshot.courseId) ?: return false
        val round = RoundEngine.restore(course, snapshot) ?: return false
        begin(round)
        return true
    }

    suspend fun hasRoundInProgress(): Boolean = stateFlow.value.round != null || inProgressStore.load() != null

    private fun begin(round: RoundState) {
        stateFlow.value = SessionState(round = round)
        RoundTrackingService.start(context)
        startSensors()
        persist()
    }

    // --- Actions ---

    fun confirmShot(clubId: String, rating: ShotRating) = change { RoundEngine.confirmShot(it, clubId, rating) }

    fun discardPending() = change { RoundEngine.discardPending(it) }

    fun addManualShot() = change { RoundEngine.addManualShot(it, System.currentTimeMillis()) }

    fun markOnGreen() = change { RoundEngine.markOnGreen(it) }

    fun finishHole(putts: Int) {
        change { RoundEngine.finishHole(it, putts) }
        if (stateFlow.value.round?.phase == HolePhase.RoundComplete) finishRound()
    }

    fun startNextHole() = change { RoundEngine.advanceToNextHole(it) }

    /** Saves the round and ends it. Holes already scored are kept. */
    fun finishRound() {
        val current = stateFlow.value.round ?: return
        scope.launch {
            val saved = RoundEngine.toRound(current, finishedAtMs = System.currentTimeMillis())
            roundRepository.save(saved)
            phoneSync.sendRound(saved)
            inProgressStore.clear()
            stopSensors()
            RoundTrackingService.stop(context)
            stateFlow.value = SessionState(finishedRoundId = saved.id)
        }
    }

    /** Clears the finished round, once the summary has been shown. */
    fun acknowledgeFinished() {
        if (stateFlow.value.finishedRoundId != null) stateFlow.value = SessionState()
    }

    // --- Sensors ---

    private fun startSensors() {
        stopSensors()
        val location = locationSource.locations()
            .onEach { fix ->
                positionHistory.add(fix.timestampMs, fix.position)
                stateFlow.update { it.copy(hasGpsFix = true, accuracyMeters = fix.accuracyMeters) }
                change { RoundEngine.onPosition(it, fix.position) }
                maybeStartNextHole(fix.position)
            }
            .catch { error -> stateFlow.update { it.copy(error = error.message) } }
            .launchIn(scope)

        val swings = swingSource.swings()
            .onEach { swing ->
                val current = stateFlow.value.round ?: return@onEach
                val position = positionHistory.nearest(swing.timestampMs) ?: current.position ?: return@onEach
                val before = current.pendingSwings.size
                change { RoundEngine.onSwingDetected(it, position, swing.timestampMs) }
                if ((stateFlow.value.round?.pendingSwings?.size ?: 0) > before) haptics.swingDetected()
            }
            .launchIn(scope)

        sensorJobs = listOf(location, swings)
    }

    private fun stopSensors() {
        sensorJobs.forEach { it.cancel() }
        sensorJobs = emptyList()
    }

    /** Starts the next hole when the player walks up to its tee. */
    private fun maybeStartNextHole(position: LatLng) {
        val current = stateFlow.value.round ?: return
        val next = current.nextHole ?: return
        if (current.phase == HolePhase.HoleComplete && Geo.distanceMeters(position, next.tee) <= ARRIVE_AT_TEE_METERS) {
            startNextHole()
        }
    }

    // --- State plumbing ---

    private fun change(transform: (RoundState) -> RoundState) {
        stateFlow.update { current ->
            val round = current.round ?: return@update current
            current.copy(round = transform(round))
        }
        persist()
    }

    private fun persist() {
        val round = stateFlow.value.round ?: return
        // Position changes on every GPS fix. The saved snapshot doesn't include it, so most fixes skip the write.
        val snapshot = RoundEngine.snapshot(round)
        if (snapshot == lastSavedSnapshot) return
        lastSavedSnapshot = snapshot
        scope.launch { inProgressStore.save(snapshot) }
    }

    private var lastSavedSnapshot: com.justneel.golfrangefinder.shared.round.RoundSnapshot? = null

    private companion object {
        const val ARRIVE_AT_TEE_METERS = 20.0
    }
}
