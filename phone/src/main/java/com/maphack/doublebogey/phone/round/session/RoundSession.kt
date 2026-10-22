package com.maphack.doublebogey.phone.round.session

import com.maphack.doublebogey.phone.data.bag.ClubBagRepository
import com.maphack.doublebogey.phone.data.course.CourseRepository
import com.maphack.doublebogey.phone.data.imagery.CourseImagery
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.phone.data.round.InProgressRoundStore
import com.maphack.doublebogey.phone.data.round.RoundRepository
import com.maphack.doublebogey.phone.di.ApplicationScope
import com.maphack.doublebogey.phone.sync.ClubDistancesFeed
import com.maphack.doublebogey.phone.sync.WatchLauncher
import com.maphack.doublebogey.phone.sync.WatchSync
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.round.Device
import com.maphack.doublebogey.phone.debug.DebugLog
import com.maphack.doublebogey.shared.round.summary
import com.maphack.doublebogey.shared.round.HoleTracker
import com.maphack.doublebogey.shared.round.HoleTracking
import com.maphack.doublebogey.shared.round.LiveRound
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.shared.settings.TrackingTuning
import com.maphack.doublebogey.shared.round.RoundMerge
import com.maphack.doublebogey.shared.round.RoundSnapshot
import com.maphack.doublebogey.shared.round.RoundState
import com.maphack.doublebogey.shared.round.ShotRating
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Thrown when a round is started while another is still under way. */
class RoundInProgressException : IllegalStateException("A round is already in progress")

/** What the session knows, for screens to show. */
data class SessionState(
    val round: RoundState? = null,
    /** What the phone knows about the player on the hole being played. It isn't part of the round, so it isn't saved or sent. */
    val tracking: HoleTracking = HoleTracking(),
    /** Set when the round has been saved to the round history. */
    val finishedRoundId: String? = null,
    /** Set when the player ended the round without saving it. */
    val roundDiscarded: Boolean = false,
    /** True when the last attempt to send something to the watch failed. The watch catches up when it connects. */
    val watchSyncFailed: Boolean = false,
)

/**
 * The round in progress, as the phone sees it. The phone starts every round and is the source of truth. It sends
 * the course and its first copy of the round to the watch, then keeps its own copy and takes in the watch's.
 * Every change made here goes to the watch as the phone's copy. [RoundMerge] decides which copy wins when the
 * two differ. The finished round is saved to the round history here.
 *
 * The session lives as long as the app process. The round is saved after every change, so it survives the app
 * being closed.
 */
@Singleton
class RoundSession @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    private val courseRepository: CourseRepository,
    private val courseImagery: CourseImagery,
    private val roundRepository: RoundRepository,
    private val inProgressStore: InProgressRoundStore,
    private val clubBagRepository: ClubBagRepository,
    private val watchSync: WatchSync,
    private val watchLauncher: WatchLauncher,
    private val appSettings: AppSettingsRepository,
    private val clubDistancesFeed: ClubDistancesFeed,
) {
    private val stateFlow = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = stateFlow.asStateFlow()

    /** The highest revision seen in a copy from the watch, so the next change here counts as newer than it. */
    @Volatile
    private var seenRevision = 0L

    private val lock = Mutex()
    private val finishing = AtomicBoolean(false)
    private val outgoingCopy = MutableStateFlow<RoundSnapshot?>(null)
    private var lastSavedSnapshot: RoundSnapshot? = null
    private var lastPublished: RoundSnapshot? = null

    /** The round the watch was last sent in full, so a resumed round is only sent again when the watch may not have it. */
    private var watchHasRoundId: String? = null

    /** The limits for swings and tees, from Settings in debug builds. */
    @Volatile
    private var tuning = TrackingTuning()

    init {
        scope.launch { appSettings.settings.collect { tuning = it.forWatch.tuning } }
        // Turning aerial images on or off applies to the round in progress, not only to the next one.
        scope.launch {
            appSettings.settings.map { it.aerialImagery }.distinctUntilChanged().drop(1).collect { onAerialImageryChanged() }
        }
        // A shot counts toward the watch's club distances as soon as its distance is known, not when the round is saved.
        scope.launch {
            stateFlow.map { it.round?.allShots.orEmpty() }.distinctUntilChanged().collect { clubDistancesFeed.setLive(it) }
        }
        // One collector sends copies in order. A copy that is replaced before it is sent is skipped.
        scope.launch {
            outgoingCopy.filterNotNull().collectLatest { copy ->
                val result = runCatching { watchSync.sendRoundCopy(copy) }
                val sent = result.isSuccess
                DebugLog.log("Phone sync") { "sent copy to watch ok=$sent ${copy.summary()}" + (result.exceptionOrNull()?.let { " error=$it" } ?: "") }
                stateFlow.update { it.copy(watchSyncFailed = !sent) }
            }
        }
    }

    /**
     * Starts a round on [courseId] at [startingHole], played from the scorecard tee [teeId] when given, and sends the course, the club bag, and the round to the
     * watch. The map tiles download in the background and go to the watch as each hole's image is ready. The round starts even when the watch can't be reached: [SessionState.watchSyncFailed]
     * is set, and the watch catches up when it connects.
     *
     * @throws RoundInProgressException if a round is already under way.
     */
    suspend fun start(courseId: Long, startingHole: Int, teeId: String? = null) = lock.withLock {
        loadSavedRound()
        if (stateFlow.value.round != null) throw RoundInProgressException()
        val course = courseRepository.get(courseId) ?: error("Course not found")
        check(course.holes.isNotEmpty()) { "Course has no holes" }

        DebugLog.log("Phone round") { "start course=$courseId hole=$startingHole tee=$teeId" }
        val now = System.currentTimeMillis()
        val round = RoundMerge.revised(
            RoundEngine.start(course, startingHole, UUID.randomUUID().toString(), now, teeId),
            Device.Phone, now, seenRevision,
        )
        val holesInPlayOrder = round.holes.map { it.ref }
        val synced = runCatching {
            // Old round copies would otherwise sit on the Data Layer until the next round. The watch forgets a course
            // when its round ends, so the course is cleared and sent again, even if it hasn't changed.
            watchSync.deleteRoundCopies()
            watchSync.deleteCourseData()
            watchSync.sendCourse(course)
            watchSync.sendBag(clubBagRepository.bag.first())
        }
        DebugLog.log("Phone sync") { "sent course and bag to watch ok=${synced.isSuccess}" + (synced.exceptionOrNull()?.let { " error=$it" } ?: "") }

        finishing.set(false)
        stateFlow.value = SessionState(round = round, watchSyncFailed = !synced.isSuccess)
        persist()
        publishCopy()
        if (synced.isSuccess) watchHasRoundId = round.roundId
        courseImagery.begin(course, holesInPlayOrder)
        sendRestToWatch(round)
    }

    /**
     * Opens the watch app, and sends the images of the holes as the phone finishes downloading their tiles. Opening the app is a convenience, so a watch
     * that can't be reached doesn't fail the round. The watch catches up when it connects, and shows the round when
     * someone opens the app.
     */
    private fun sendRestToWatch(round: RoundState) {
        val courseId = round.course.osmId
        scope.launch {
            val opened = runCatching { watchLauncher.openRound(round.roundId) }
            DebugLog.log("Phone sync") { "opened watch app ok=${opened.isSuccess}" + (opened.exceptionOrNull()?.let { " error=$it" } ?: "") }
        }
        sendImagesToWatch(courseId)
    }

    /** Sends each image to the watch as the phone completes it. Replaces any send already running. */
    private fun sendImagesToWatch(courseId: Long) {
        imageryJob?.cancel()
        imageryJob = scope.launch {
            // The watch never fetches imagery itself: it draws what the phone sends. Each image goes once it's complete,
            // which is the order the phone downloads them in. A hole that never gets one is drawn as shapes.
            val sent = mutableSetOf<Int>()
            courseImagery.ready.filter { it.courseId == courseId }.collect { ready ->
                for (ref in ready.refs) {
                    if (ref in sent) continue
                    val result = runCatching { sendImage(courseId, ref) }
                    DebugLog.log("Phone sync") { "sent image $ref to watch ok=${result.isSuccess}" + (result.exceptionOrNull()?.let { " error=$it" } ?: "") }
                    if (result.isFailure) {
                        stateFlow.update { it.copy(watchSyncFailed = true) }
                        break
                    }
                    sent += ref
                }
            }
        }
    }

    /** The job that sends images to the watch as the phone completes them. */
    private var imageryJob: Job? = null

    /**
     * Sends a round that was already under way to the watch again: the course, the bag, and the round,
     * then opens the watch app. It's for a round the phone picks up after the app was closed, when the watch may have
     * been reinstalled or may never have got the round. Nothing is deleted first, so the watch keeps its own copy. The
     * Data Layer skips what it already has.
     */
    private suspend fun resendToWatch(round: RoundState) {
        val course = courseRepository.get(round.course.osmId)
        if (course == null) {
            DebugLog.log("Phone sync") { "resume: the phone has no saved course ${round.course.osmId}, nothing to resend" }
            return
        }
        DebugLog.log("Phone sync") { "resume: sending ${round.summary()} to the watch again" }
        val synced = runCatching {
            watchSync.sendCourse(course)
            watchSync.sendBag(clubBagRepository.bag.first())
            lastPublished = null
            publishCopy()
        }
        DebugLog.log("Phone sync") { "resume: resent course, bag and round ok=${synced.isSuccess}" + (synced.exceptionOrNull()?.let { " error=$it" } ?: "") }
        if (synced.isSuccess) watchHasRoundId = round.roundId else stateFlow.update { it.copy(watchSyncFailed = true) }
        sendRestToWatch(round)
    }

    /** Sends one image, a hole's or the whole course's. An image the phone can't build yet is skipped, because the map works without one. */
    private suspend fun sendImage(courseId: Long, ref: Int) {
        courseImagery.encoded(courseId, ref)?.let { watchSync.sendImagery(courseId, ref, it.jpeg, it.boundsJson) }
    }

    /**
     * The player turned aerial images on or off in Settings. The round in progress follows: off stops the downloads and
     * clears the images that are ready, so every map is drawn from the hole's shapes. On downloads what is missing (tiles
     * already saved aren't fetched again) and sends the images to the watch. The watch gets the setting with the other
     * settings and draws its maps to match.
     */
    private suspend fun onAerialImageryChanged() = lock.withLock {
        val round = stateFlow.value.round ?: return@withLock
        if (round.complete) return@withLock
        DebugLog.log("Phone sync") { "aerial images changed in Settings: restarting the images of course ${round.course.osmId}" }
        val course = courseRepository.get(round.course.osmId) ?: return@withLock
        val refs = round.holes.map { it.ref }
        courseImagery.begin(course, refs.drop(round.holeIndex) + refs.take(round.holeIndex))
        sendImagesToWatch(course.osmId)
    }

    /** Continues the round saved on the phone. Returns false if there isn't one. */
    suspend fun resume(): Boolean = lock.withLock {
        loadSavedRound()
        val round = stateFlow.value.round
        DebugLog.log("Phone round") { "resume: " + (round?.summary() ?: "no round saved") }
        round ?: return@withLock false
        // The tiles the round needs download again if the app was closed before they finished.
        if (courseImagery.ready.value.courseId != round.course.osmId) {
            val order = round.holes.map { it.ref }.let { refs -> refs.drop(round.holeIndex) + refs.take(round.holeIndex) }
            courseImagery.begin(round.course, order)
        }
        // A round the watch hasn't been given in this run of the app goes to it again, and the watch app opens.
        if (round.roundId != watchHasRoundId) resendToWatch(round)
        true
    }

    /** Takes in the watch's copy of a round. See [RoundMerge] for which copy wins. */
    suspend fun onWatchCopy(copy: RoundSnapshot) = lock.withLock {
        seenRevision = maxOf(seenRevision, copy.revisionInfo.revision)
        loadSavedRound()
        val current = stateFlow.value.round
        // Only the phone starts a round, so a copy of a round the phone doesn't have is an old one: the phone ended it, or
        // discarded it, and the watch's last copy is still on the Data Layer. It must not bring the round back.
        DebugLog.log("Phone sync") {
            "got watch copy ${copy.summary()}: " + when {
                current == null -> "ignored, the phone has no round"
                current.roundId != copy.roundId -> "ignored, the phone's round is ${current.roundId.take(8)}"
                else -> "merging with ${current.summary()}"
            }
        }
        if (current != null && current.roundId == copy.roundId) merge(copy)
    }

    /**
     * Records where the player is, for the map and for a shot added by hand, and notices when they reach the green.
     * A position isn't part of the round, so a fix on its own isn't saved or sent.
     */
    fun onPosition(position: LatLng) = change { HoleTracker.onPosition(it, position) }

    // --- Actions ---

    /** Adds a shot the player hit that wasn't detected, once they've picked its club. */
    fun addShot(clubId: String, rating: ShotRating, position: LatLng, timestampMs: Long, swingId: String? = null) =
        change { HoleTracker.addShot(it, clubId, rating, position, timestampMs, swingId) }

    fun markOnGreen() = change { HoleTracker.markOnGreen(it) }

    /** Says the last shot ended where the player stands. */
    fun markBallHere() = change { HoleTracker.markBallHere(it) }

    fun deleteShot(strokeNumber: Int) = change { HoleTracker.deleteShot(it, strokeNumber) }

    /** Moves the round on to a later hole, leaving the holes in between unscored. */
    fun goToHole(holeRef: Int) = change { HoleTracker.goToHole(it, holeRef) }

    /** Sets the score of a hole other than the one being played, replacing it or adding one that was skipped. */
    fun editHoleScore(holeRef: Int, shotCount: Int, putts: Int, penalties: Int? = null) = change { HoleTracker.editHoleScore(it, holeRef, shotCount, putts, penalties) }

    fun finishHole(putts: Int, strokeAdjustment: Int? = null, penalties: Int? = null) = change { HoleTracker.finishHole(it, putts, strokeAdjustment, penalties) }

    /** Ends the round and saves it to the round history. Holes already scored are kept. */
    fun endRound() = change { HoleTracker.endRound(it) }

    /** Ends the round and drops it: it isn't saved to the history, and the watch drops it too. */
    fun discardRound() = change { HoleTracker.discardRound(it) }

    /** Clears the finished or discarded round, once the screen has shown what happened. */
    fun acknowledgeFinished() {
        if (stateFlow.value.finishedRoundId != null || stateFlow.value.roundDiscarded) {
            stateFlow.update { it.copy(finishedRoundId = null, roundDiscarded = false) }
        }
    }

    // --- State plumbing ---

    /** Loads the round saved on the phone, if the session doesn't have one. Call it while holding [lock]. */
    private suspend fun loadSavedRound() {
        if (stateFlow.value.round != null) return
        val snapshot = inProgressStore.load() ?: return
        val course = courseRepository.get(snapshot.courseId) ?: return
        val round = RoundEngine.restore(course, snapshot)
        DebugLog.log("Phone round") { "loaded the saved round: " + (round?.summary() ?: "it doesn't fit the course") }
        round ?: return
        finishing.set(false)
        stateFlow.update { it.copy(round = round) }
        lastSavedSnapshot = snapshot
        publishCopy()
    }

    private fun merge(copy: RoundSnapshot) {
        val before = stateFlow.value.round ?: return
        stateFlow.update { s ->
            val round = s.round ?: return@update s
            val merged = RoundMerge.applyRemote(round, copy)
            // What the phone tracked belongs to the hole it was on, so a copy that moved the round to another hole starts fresh.
            val tracking = if (merged.currentHole.ref == round.currentHole.ref) s.tracking else s.tracking.forNextHole()
            s.copy(round = merged, tracking = tracking)
        }
        val merged = stateFlow.value.round ?: return
        DebugLog.log("Phone sync") { if (merged !== before) "merge: took the watch's copy -> ${merged.summary()}" else "merge: kept the phone's round" }
        if (merged !== before) {
            // The watch's copy won, so the watch already has this state.
            lastPublished = RoundEngine.snapshot(merged)
            persist()
            finishIfComplete()
        }
    }

    /** Applies [transform] to the round. A change to the round is saved, sent to the watch, and marked as a new revision. */
    private fun change(transform: (LiveRound) -> LiveRound) {
        stateFlow.update { current ->
            val round = current.round ?: return@update current
            val after = transform(LiveRound(round, current.tracking, tuning))
            val next = RoundMerge.revisedIfChanged(round, after.round, Device.Phone, System.currentTimeMillis(), seenRevision)
            current.copy(round = next, tracking = after.tracking)
        }
        persist()
        publishCopy()
        finishIfComplete()
    }

    /** Saves the round to the round history and stops tracking it once it's complete, whichever device completed it. */
    private fun finishIfComplete() {
        val current = stateFlow.value.round ?: return
        if (!current.complete || !finishing.compareAndSet(false, true)) return
        DebugLog.log("Phone round") { "round is over: ${current.summary()}" }
        scope.launch {
            // A round with no saved holes has nothing to keep, so it's dropped as if it were discarded.
            // The watch has dropped the course by now, so what's left on the Data Layer would only bring it back.
            runCatching { watchSync.deleteCourseData() }
            imageryJob?.cancel()
            runCatching { courseImagery.end(current.course.osmId) }
            if (current.discarded || current.completedHoles.isEmpty()) {
                inProgressStore.clear()
                lastSavedSnapshot = null
                stateFlow.update { it.copy(round = null, tracking = HoleTracking(), roundDiscarded = true) }
                return@launch
            }
            val saved = RoundEngine.toRound(current, finishedAtMs = System.currentTimeMillis())
            roundRepository.save(saved)
            inProgressStore.clear()
            lastSavedSnapshot = null
            stateFlow.update { it.copy(round = null, tracking = HoleTracking(), finishedRoundId = saved.id) }
        }
    }

    private fun persist() {
        val round = stateFlow.value.round ?: return
        val snapshot = RoundEngine.snapshot(round)
        if (snapshot == lastSavedSnapshot) return
        lastSavedSnapshot = snapshot
        scope.launch { inProgressStore.save(snapshot) }
    }

    /** Sends the phone's copy to the watch, unless the watch already has this state. */
    private fun publishCopy() {
        val round = stateFlow.value.round ?: return
        val snapshot = RoundEngine.snapshot(round)
        if (snapshot == lastPublished) return
        lastPublished = snapshot
        outgoingCopy.value = snapshot
    }
}
