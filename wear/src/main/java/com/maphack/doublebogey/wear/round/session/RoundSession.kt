package com.maphack.doublebogey.wear.round.session

import com.maphack.doublebogey.shared.round.summary
import com.maphack.doublebogey.wear.debug.DebugLog
import com.maphack.doublebogey.wear.debug.DebugUi
import com.maphack.doublebogey.wear.debug.SensorLog
import com.maphack.doublebogey.wear.debug.SwingRecorder
import android.content.Context
import com.maphack.doublebogey.shared.geo.Geo
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.geo.PositionHistory
import com.maphack.doublebogey.shared.round.Device
import com.maphack.doublebogey.shared.round.HoleTracker
import com.maphack.doublebogey.shared.settings.TrackingTuning
import com.maphack.doublebogey.shared.round.HoleTracking
import com.maphack.doublebogey.shared.round.LiveRound
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.shared.round.RoundMerge
import com.maphack.doublebogey.shared.round.RoundSnapshot
import com.maphack.doublebogey.shared.round.RoundState
import com.maphack.doublebogey.shared.round.ShotRating
import com.maphack.doublebogey.wear.data.course.CourseRepository
import com.maphack.doublebogey.wear.data.exercise.ExerciseRecorder
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import com.maphack.doublebogey.wear.data.imagery.ImageryRepository
import com.maphack.doublebogey.wear.data.location.LocationSource
import com.maphack.doublebogey.wear.data.round.InProgressRoundStore
import com.maphack.doublebogey.wear.data.round.RoundRepository
import com.maphack.doublebogey.wear.data.swing.SwingSource
import com.maphack.doublebogey.wear.di.ApplicationScope
import com.maphack.doublebogey.wear.BuildConfig
import com.maphack.doublebogey.wear.haptics.Haptics
import com.maphack.doublebogey.wear.service.RoundTrackingService
import com.maphack.doublebogey.wear.sync.PhoneSync
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** What the session knows, for screens to show. */
data class SessionState(
    /** What the watch knows about the player on the hole being played. It isn't part of the round, so it isn't saved or sent. */
    val tracking: HoleTracking = HoleTracking(),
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
 *
 * The phone starts the round and holds its own copy. This session follows it: [onPhoneCopy] takes in each copy
 * the phone sends, and every change made here goes back to the phone as this device's copy. [RoundMerge] decides
 * which copy wins when the two differ.
 */
@Singleton
class RoundSession @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val scope: CoroutineScope,
    private val courseRepository: CourseRepository,
    private val imageryRepository: ImageryRepository,
    private val roundRepository: RoundRepository,
    private val inProgressStore: InProgressRoundStore,
    private val locationSource: LocationSource,
    private val swingSource: SwingSource,
    private val haptics: Haptics,
    private val phoneSync: PhoneSync,
    private val exerciseRecorder: ExerciseRecorder,
    private val watchSettings: WatchSettingsRepository,
) {
    private val stateFlow = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = stateFlow.asStateFlow()

    private val positionHistory = PositionHistory()
    private var sensorJobs = emptyList<Job>()

    /** False while the swing sensor only runs to record, so the swings it finds don't count. */
    @Volatile private var acceptingSwings = true

    /** The highest revision seen in a copy from the phone, so the next change here counts as newer than it. */
    @Volatile
    private var seenRevision = 0L

    /** A copy from the phone that waits for its course to arrive. */
    @Volatile
    private var copyWaitingForCourse: RoundSnapshot? = null

    private val remoteLock = Mutex()
    private val finishing = AtomicBoolean(false)
    private val outgoingCopy = MutableStateFlow<RoundSnapshot?>(null)
    private var trackingStarted = false

    /** The limits for swings and tees, from the phone's Settings in debug builds. */
    @Volatile
    private var tuning = TrackingTuning()

    init {
        scope.launch { watchSettings.settings.collect { tuning = it.tuning } }
        // One collector sends copies in order. A copy that is replaced before it is sent is skipped.
        scope.launch {
            outgoingCopy.filterNotNull().collectLatest { phoneSync.sendRoundCopy(it) }
        }
    }

    /**
     * Starts a new round on this watch, without the phone. The phone normally starts rounds, so this is for
     * debug builds. Replaces any round already in progress.
     */
    fun start(courseId: Long, startingHole: Int, teeId: String? = null) {
        stopSensors()
        scope.launch { exerciseRecorder.abandon() }
        stateFlow.value = SessionState(loading = true)
        scope.launch {
            val course = courseRepository.course(courseId)
            if (course == null || course.holes.isEmpty()) {
                stateFlow.value = SessionState(error = "Course not found")
                return@launch
            }
            val now = System.currentTimeMillis()
            val round = RoundMerge.revised(
                RoundEngine.start(course, startingHole, UUID.randomUUID().toString(), now, teeId),
                Device.Watch, now, seenRevision,
            )
            begin(round, publish = true)
        }
    }

    /** Continues the round saved on this watch. Returns false if there isn't one. */
    suspend fun resume(): Boolean {
        // Older versions kept every round. The watch keeps only the last one finished.
        runCatching { roundRepository.trim() }
        if (stateFlow.value.round != null) return true
        val snapshot = inProgressStore.load()
        val course = snapshot?.let { courseRepository.course(it.courseId) }
        val round = if (snapshot != null && course != null) RoundEngine.restore(course, snapshot) else null
        DebugLog.log("Watch round") {
            "resume: " + when {
                snapshot == null -> "no round saved on the watch"
                course == null -> "saved ${snapshot.summary()} but the watch has no course ${snapshot.courseId}"
                round == null -> "saved ${snapshot.summary()} doesn't fit the course"
                else -> "continuing ${round.summary()}"
            }
        }
        round ?: return false
        begin(round, publish = true)
        return true
    }

    suspend fun hasRoundInProgress(): Boolean = stateFlow.value.round != null || inProgressStore.load() != null

    /**
     * Starts GPS and swing tracking and the foreground service, if they aren't running. Call it when the app is on
     * screen. Android only lets an app start the service from the foreground, so a round that arrived while the
     * app was in the background gets its service here.
     */
    fun ensureTracking() {
        if (stateFlow.value.round == null) return
        startTrackingService()
        if (sensorJobs.isEmpty()) startSensors()
    }

    /** Starts the service and sensors again. Call it after the player grants location permission. */
    fun restartTracking() {
        if (stateFlow.value.round == null) return
        startTrackingService()
        startSensors()
    }

    private fun begin(round: RoundState, publish: Boolean) {
        finishing.set(false)
        stateFlow.value = SessionState(round = round)
        startTrackingService()
        startSensors()
        persist()
        if (publish) publishCopy() else lastPublished = RoundEngine.snapshot(round)
    }

    // --- Copies from the phone ---

    /**
     * Takes in the phone's copy of a round. If there's no round here, this starts following it, once its course
     * is on the watch. If this watch has the same round, the copy that wins is kept. A copy of a round that's
     * already finished is ignored.
     */
    suspend fun onPhoneCopy(copy: RoundSnapshot) = remoteLock.withLock {
        seenRevision = maxOf(seenRevision, copy.revisionInfo.revision)
        val current = stateFlow.value.round
        DebugLog.log("Watch sync") {
            "got phone copy ${copy.summary()}: " + when {
                current == null -> "the watch has no round, trying to follow it"
                current.roundId == copy.roundId -> "merging with ${current.summary()}"
                copy.startedAtMs > current.startedAtMs && !copy.complete -> "a newer round than ${current.roundId.take(8)}, moving on to it"
                else -> "ignored, the watch's round is ${current.roundId.take(8)}"
            }
        }
        when {
            current == null -> follow(copy)
            current.roundId == copy.roundId -> merge(copy)
            // The phone started a different, newer round. The phone is the source of truth, so this watch moves on.
            copy.startedAtMs > current.startedAtMs && !copy.complete -> {
                stopSensors()
                exerciseRecorder.abandon()
                inProgressStore.clear()
                // The new round may use the same course, which the watch still needs.
                if (copy.courseId != current.course.osmId) forgetCourse(current.course.osmId)
                stateFlow.value = SessionState()
                follow(copy)
            }
        }
    }

    /** Call when a course has been saved on the watch, so a round that was waiting for it can start. */
    fun onCourseSaved(courseId: Long) {
        val waiting = copyWaitingForCourse?.takeIf { it.courseId == courseId }
        DebugLog.log("Watch sync") { "course $courseId saved; " + if (waiting != null) "following the round that was waiting for it" else "no round was waiting for it" }
        waiting ?: return
        copyWaitingForCourse = null
        scope.launch { onPhoneCopy(waiting) }
    }

    private suspend fun follow(copy: RoundSnapshot) {
        val alreadySaved = roundRepository.get(copy.roundId) != null
        if (copy.complete || alreadySaved) {
            DebugLog.log("Watch sync") { "not following ${copy.summary()}: " + if (copy.complete) "it's already over" else "the watch already saved this round as finished" }
            return
        }
        val course = courseRepository.course(copy.courseId)
        if (course == null) {
            DebugLog.log("Watch sync") { "can't follow ${copy.summary()} yet: the watch has no course ${copy.courseId}, waiting for it" }
            copyWaitingForCourse = copy
            return
        }
        copyWaitingForCourse = null
        val round = RoundEngine.restore(course, copy)
        DebugLog.log("Watch sync") { if (round != null) "following ${round.summary()}" else "can't follow ${copy.summary()}: it doesn't fit the course" }
        round ?: return
        begin(round, publish = false)
    }

    private fun merge(copy: RoundSnapshot) {
        val before = stateFlow.value.round ?: return
        stateFlow.update { s ->
            val round = s.round ?: return@update s
            val merged = RoundMerge.applyRemote(round, copy)
            // What the watch tracked belongs to the hole it was on, so a copy that moved the round to another hole starts fresh.
            val tracking = if (merged.currentHole.ref == round.currentHole.ref) s.tracking else s.tracking.forNextHole()
            s.copy(round = merged, tracking = tracking)
        }
        val merged = stateFlow.value.round ?: return
        DebugLog.log("Watch sync") { if (merged !== before) "merge: took the phone's copy -> ${merged.summary()}" else "merge: kept the watch's round" }
        if (merged !== before) {
            // The phone's copy won, so the phone already has this state.
            lastPublished = RoundEngine.snapshot(merged)
            persist()
            finishIfComplete()
        }
    }

    // --- Actions ---

    fun confirmShot(clubId: String, rating: ShotRating, swingId: String? = null) = change { HoleTracker.confirmShot(it, clubId, rating, swingId) }

    fun discardPending() {
        confirmTimeout?.cancel()
        change { HoleTracker.discardPending(it) }
    }

    /**
     * True while the player adds a shot by hand. A swing detected then is ignored, so it doesn't stack another club
     * choice behind the one on screen.
     */
    @Volatile
    var addingShotByHand = false

    private var confirmTimeout: Job? = null

    /**
     * Holds the 30 second limit on choosing a club while the player rates the hit ([hold] true), and starts it over when they go
     * back to the clubs.
     */
    fun holdConfirmation(hold: Boolean) {
        confirmTimeout?.cancel()
        if (!hold) stateFlow.value.tracking.pendingSwings.firstOrNull()?.let { armConfirmTimeout(it.timestampMs) }
    }

    /** Drops the swing waiting for a club if the player hasn't chosen one in [TrackingTuning.confirmSeconds]. */
    private fun armConfirmTimeout(swingTimestampMs: Long) {
        confirmTimeout?.cancel()
        confirmTimeout = scope.launch {
            delay(tuning.confirmTimeoutMs)
            if (stateFlow.value.tracking.pendingSwings.firstOrNull()?.timestampMs != swingTimestampMs) return@launch
            DebugLog.log("Watch sensors") { "no club chosen in ${tuning.confirmSeconds.toInt()} s: not a shot" }
            SwingRecorder.label("false_positive", swingTimestampMs)
            change { HoleTracker.discardPending(it) }
        }
    }

    /** Adds a shot the player hit that wasn't detected, once they've picked its club. */
    fun addShot(clubId: String, rating: ShotRating, position: LatLng, timestampMs: Long, swingId: String? = null) =
        change { HoleTracker.addShot(it, clubId, rating, position, timestampMs, swingId) }

    fun markOnGreen() {
        val state = stateFlow.value
        val round = state.round
        val position = state.tracking.position
        DebugLog.log("Watch green") {
            "the player marked the green by hand (Save score) on hole ${round?.currentHole?.ref}: " +
                (if (round != null && position != null) "${round.currentHole.distanceToGreenMeters(position).roundToInt()} m from the green" else "no position") +
                ", GPS accuracy ${state.accuracyMeters ?: "unknown"} m, already on the green by GPS=${state.tracking.onGreen}"
        }
        change { HoleTracker.markOnGreen(it) }
    }

    private var lastGreenLogMs = 0L

    /**
     * Logs how far each GPS fix is from the green while the player is coming to it, every 5 s from 80 m out, and when a fix puts them
     * on it, so a log can say whether the watch was close enough for the Save hole button (within [TrackingTuning.greenReachMeters] of
     * the green) and how good the GPS was.
     */
    private fun logGreenApproach(fix: com.maphack.doublebogey.wear.data.location.PlayerLocation, wasOnGreen: Boolean) {
        val state = stateFlow.value
        val round = state.round ?: return
        if (round.complete) return
        val hole = round.currentHole
        val meters = hole.distanceToGreenMeters(fix.position)
        if (!wasOnGreen && state.tracking.onGreen) {
            DebugLog.log("Watch green") { "reached the green by GPS on hole ${hole.ref}: ${meters.roundToInt()} m from it, accuracy ${fix.accuracyMeters} m" }
            return
        }
        if (state.tracking.onGreen || meters > GREEN_LOG_RANGE_METERS || fix.timestampMs - lastGreenLogMs < GREEN_LOG_EVERY_MS) return
        lastGreenLogMs = fix.timestampMs
        DebugLog.log("Watch green") {
            "hole ${hole.ref}: ${meters.roundToInt()} m from the green, accuracy ${fix.accuracyMeters} m, needs ${tuning.greenReachMeters.roundToInt()} m " +
                "(greenFromGps=${tuning.greenFromGps}, mapped green=${hole.green != null})"
        }
    }

    /** Says the player is at the tee, when GPS doesn't. The watch buzzes once, so the player knows it counted. */
    fun markAtTee() {
        change { HoleTracker.markAtTee(it) }
        haptics.saved()
    }

    /** Says the last shot ended where the player stands. */
    /** Says the last shot ended where the player stands. The watch buzzes once, so the player knows it counted. */
    fun markBallHere() {
        change { HoleTracker.markBallHere(it) }
        haptics.saved()
    }

    fun deleteShot(strokeNumber: Int) = change { HoleTracker.deleteShot(it, strokeNumber) }

    fun deletePendingSwing(index: Int) = change { HoleTracker.deletePendingSwing(it, index) }

    fun finishHole(putts: Int, strokeAdjustment: Int? = null, penalties: Int? = null) = change { HoleTracker.finishHole(it, putts, strokeAdjustment, penalties) }

    /** Adds penalty strokes to the hole being played. */
    /** Adds a shot with no club and no position to the hole in play. The watch buzzes once, so the player knows it counted. */
    fun addUntrackedShot() {
        change { HoleTracker.addUntrackedShot(it) }
        haptics.saved()
    }

    fun addPenaltyStrokes(count: Int) = change { HoleTracker.addPenaltyStrokes(it, count) }

    /** Moves the round on to a later hole, leaving the holes in between unscored. */
    fun goToHole(holeRef: Int) = change { HoleTracker.goToHole(it, holeRef) }

    /** Sets the score of a hole other than the one being played, replacing it or adding one that was skipped. */
    fun editHoleScore(holeRef: Int, shotCount: Int, putts: Int, penalties: Int? = null) = change { HoleTracker.editHoleScore(it, holeRef, shotCount, putts, penalties) }

    /** Clears the finished round, once the summary has been shown. */
    fun acknowledgeFinished() {
        if (stateFlow.value.finishedRoundId != null) stateFlow.value = SessionState()
    }

    /** Saves the round and stops tracking once the round is complete, whether this watch or the phone completed it. */
    private fun finishIfComplete() {
        val current = stateFlow.value.round ?: return
        if (!current.complete || !finishing.compareAndSet(false, true)) return
        DebugLog.log("Watch round") { "round is over, saving it and closing out: ${current.summary()}" }
        scope.launch {
            val saved = RoundEngine.toRound(current, finishedAtMs = System.currentTimeMillis())
            roundRepository.save(saved)
            inProgressStore.clear()
            exerciseRecorder.finish()
            stopSensors()
            stopTrackingService()
            forgetCourse(current.course.osmId)
            stateFlow.value = SessionState(finishedRoundId = saved.id)
        }
    }

    /**
     * The watch keeps a course only while its round is in progress. The phone keeps the courses, and sends the next
     * one when a round starts.
     */
    private suspend fun forgetCourse(courseId: Long) {
        runCatching {
            courseRepository.delete(courseId)
            imageryRepository.deleteCourse(courseId)
        }
    }

    // --- Sensors ---

    private fun startSensors() {
        stopSensors()
        DebugLog.log("Watch sensors") { "starting GPS and swing detection" }
        var firstFix = true
        val location = locationSource.locations()
            .onEach { fix ->
                if (firstFix) {
                    firstFix = false
                    DebugLog.log("Watch sensors") { "first GPS fix, accuracy ${fix.accuracyMeters} m" }
                }
                SensorLog.location(fix.timestampMs, fix.position.lat, fix.position.lon, fix.accuracyMeters)
                DebugUi.record("gpsFixes") {
                    buildJsonObject { put("timestampMs", fix.timestampMs); put("lat", fix.position.lat); put("lon", fix.position.lon); put("accuracyMeters", fix.accuracyMeters) }
                }
                positionHistory.add(fix.timestampMs, fix.position)
                stateFlow.update { it.copy(hasGpsFix = true, accuracyMeters = fix.accuracyMeters) }
                val wasOnGreen = stateFlow.value.tracking.onGreen
                change { HoleTracker.onPosition(it, fix.position) }
                logGreenApproach(fix, wasOnGreen)
            }
            .catch { error -> stateFlow.update { it.copy(error = error.message) } }
            .launchIn(scope)

        // The sensor runs only when a swing could start a shot, which saves battery: not while putting, on the green, walking
        // to a tee, or after the round (HoleTracker.listensForSwings). The phone's Automatic shot tracking setting also
        // decides. Off, the sensor stops.
        val couldStartAShot = stateFlow.map { state -> state.round?.let { HoleTracker.listensForSwings(LiveRound(it, state.tracking, tuning)) } == true }
            .distinctUntilChanged()
        // With Record all sensor data on (debug builds), the sensor keeps running so the log has every reading, and the swings it
        // finds are dropped while no swing could start a shot.
        val recordAll = watchSettings.settings.map { it.recordAllSensors }.distinctUntilChanged()
            .onEach { SensorLog.enabled = it }
        val swings = combine(watchSettings.settings.map { it.autoShotTracking }.distinctUntilChanged(), couldStartAShot, recordAll) { auto, could, record ->
            (auto && could) to (auto && could || record)
        }
            .distinctUntilChanged()
            .onEach { (accepting, running) ->
                acceptingSwings = accepting
                DebugLog.log("Watch sensors") { "swing sensor ${if (running) "on" else "off"}, ${if (accepting) "taking" else "dropping"} swings" }
            }
            .map { (_, running) -> running }
            .distinctUntilChanged()
            .flatMapLatest { running -> if (running) swingSource.swings() else emptyFlow() }
            .onEach { swing ->
                // Debug builds buzz for every swing the sensor detects, whether or not the round does anything with it, so a
                // detector can be tested anywhere.
                if (BuildConfig.DEBUG && haptics.buzzOnEveryDetection) haptics.swingDetected()
                DebugLog.log("Watch sensors") { "swing detected (peak ${swing.peakDegPerSec.toInt()} deg/s for ${swing.durationMs} ms)" }
                val current = stateFlow.value.round ?: return@onEach
                if (!acceptingSwings) {
                    DebugLog.log("Watch sensors") { "swing ignored: no swing could start a shot now" }
                    return@onEach
                }
                if (addingShotByHand) {
                    DebugLog.log("Watch sensors") { "swing ignored: the player is adding a shot by hand" }
                    return@onEach
                }
                val position = positionHistory.standingAt(swing.timestampMs)
                if (position == null) {
                    DebugLog.log("Watch sensors") { "swing ignored: the player wasn't standing still" }
                    return@onEach
                }
                val replaced = stateFlow.value.tracking.pendingSwings.firstOrNull()
                val why = HoleTracker.whyIgnored(LiveRound(current, stateFlow.value.tracking, tuning), position, swing.timestampMs)
                if (why != null) {
                    DebugLog.log("Watch sensors") { "swing ignored: $why" }
                    return@onEach
                }
                change { HoleTracker.onSwingDetected(it, position, swing.timestampMs) }
                if (stateFlow.value.tracking.pendingSwings.firstOrNull()?.timestampMs == swing.timestampMs) {
                    // A newer swing takes the place of the one waiting. The older one was never answered, so it wasn't the shot.
                    if (replaced != null) {
                        DebugLog.log("Watch sensors") { "a newer swing replaces the one waiting" }
                        SwingRecorder.label("false_positive", replaced.timestampMs)
                    }
                    armConfirmTimeout(swing.timestampMs)
                    // Release builds buzz when a swing is queued to be confirmed, and so do debug builds that don't buzz for every detection.
                    if (!BuildConfig.DEBUG || !haptics.buzzOnEveryDetection) haptics.swingDetected()
                }
            }
            .launchIn(scope)

        // The phone's setting decides. Turning it on mid-round starts recording then, and turning it off drops what was measured.
        val roundId = stateFlow.value.round?.roundId
        val exercise = watchSettings.settings.map { it.recordExercise }.distinctUntilChanged()
            .onEach { record -> if (record && roundId != null) exerciseRecorder.start(roundId) else exerciseRecorder.abandon() }
            .launchIn(scope)

        sensorJobs = listOf(location, swings, exercise)
    }

    private fun stopSensors() {
        confirmTimeout?.cancel()
        addingShotByHand = false
        sensorJobs.forEach { it.cancel() }
        sensorJobs = emptyList()
    }

    private fun startTrackingService() {
        if (trackingStarted) return
        // Android refuses to start the service while the app is in the background. ensureTracking() tries again.
        trackingStarted = runCatching { RoundTrackingService.start(context) }.isSuccess
    }

    private fun stopTrackingService() {
        trackingStarted = false
        RoundTrackingService.stop(context)
    }

    // --- State plumbing ---

    /** Applies [transform] to the round. A change to the round is saved, sent to the phone, and marked as a new revision. */
    private fun change(transform: (LiveRound) -> LiveRound) {
        stateFlow.update { current ->
            val round = current.round ?: return@update current
            val after = transform(LiveRound(round, current.tracking, tuning))
            val next = RoundMerge.revisedIfChanged(round, after.round, Device.Watch, System.currentTimeMillis(), seenRevision)
            current.copy(round = next, tracking = after.tracking)
        }
        persist()
        publishCopy()
        finishIfComplete()
    }

    private fun persist() {
        val round = stateFlow.value.round ?: return
        // Position changes on every GPS fix. The saved snapshot doesn't include it, so most fixes skip the write.
        val snapshot = RoundEngine.snapshot(round)
        if (snapshot == lastSavedSnapshot) return
        lastSavedSnapshot = snapshot
        scope.launch { inProgressStore.save(snapshot) }
    }

    /** Sends this watch's copy to the phone, unless the phone already has this state. */
    private fun publishCopy() {
        val round = stateFlow.value.round ?: return
        val snapshot = RoundEngine.snapshot(round)
        if (snapshot == lastPublished) return
        lastPublished = snapshot
        outgoingCopy.value = snapshot
    }

    private var lastSavedSnapshot: RoundSnapshot? = null
    private var lastPublished: RoundSnapshot? = null

    private companion object {
        /** From this far from the green, in meters, each fix near it is logged, at most once every [GREEN_LOG_EVERY_MS]. */
        const val GREEN_LOG_RANGE_METERS = 80.0
        const val GREEN_LOG_EVERY_MS = 5_000L
    }
}
