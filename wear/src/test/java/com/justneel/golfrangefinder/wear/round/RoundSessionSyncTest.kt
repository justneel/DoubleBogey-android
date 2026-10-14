package com.justneel.golfrangefinder.wear.round

import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.Hole
import com.justneel.golfrangefinder.shared.round.Device
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.RoundEngine
import com.justneel.golfrangefinder.shared.round.RoundMerge
import com.justneel.golfrangefinder.shared.round.RoundSnapshot
import com.justneel.golfrangefinder.shared.round.RoundState
import com.justneel.golfrangefinder.shared.round.ShotRating
import com.justneel.golfrangefinder.wear.data.course.CourseRepository
import com.justneel.golfrangefinder.wear.data.imagery.ImageryRepository
import com.justneel.golfrangefinder.wear.data.course.CourseSummary
import com.justneel.golfrangefinder.wear.data.location.LocationSource
import com.justneel.golfrangefinder.wear.data.location.PlayerLocation
import com.justneel.golfrangefinder.wear.data.round.InProgressRoundStore
import com.justneel.golfrangefinder.wear.data.round.RoundRepository
import com.justneel.golfrangefinder.wear.data.swing.SwingEvent
import com.justneel.golfrangefinder.wear.data.swing.SwingSource
import com.justneel.golfrangefinder.wear.round.session.RoundSession
import com.justneel.golfrangefinder.wear.sync.PhoneSync
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import com.justneel.golfrangefinder.shared.settings.WatchSettings
import com.justneel.golfrangefinder.wear.data.exercise.ExerciseRecorder
import com.justneel.golfrangefinder.wear.data.settings.WatchSettingsRepository
import kotlinx.coroutines.flow.flowOf
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** How the watch's round follows the phone's copy and sends its own. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoundSessionSyncTest {
    private val tee = LatLng(37.98, -122.06)
    private fun north(p: LatLng, meters: Double) = LatLng(p.lat + meters / 111_195.0, p.lon)

    private val hole1 = Hole(
        ref = 1,
        line = listOf(tee, north(tee, 300.0)),
        green = north(tee, 300.0).let { g ->
            listOf(
                g.copy(lon = g.lon - 0.0001), g.copy(lon = g.lon + 0.0001),
                north(g, 15.0).copy(lon = g.lon + 0.0001), north(g, 15.0).copy(lon = g.lon - 0.0001),
            )
        },
    )
    private val hole2 = hole1.copy(ref = 2, line = hole1.line.map { it.copy(lon = it.lon + 0.01) }, green = null)
    private val course = Course(7L, "Test Course", listOf(hole1, hole2))

    private val dispatcher = UnconfinedTestDispatcher()
    private val locations = MutableSharedFlow<PlayerLocation>(extraBufferCapacity = 8)
    private val swings = MutableSharedFlow<SwingEvent>(extraBufferCapacity = 8)
    private val watchSettings = MutableStateFlow(WatchSettings())
    private val savedRounds = mutableListOf<Round>()
    private val sentToPhone = mutableListOf<RoundSnapshot>()
    private var courseOnWatch: Course? = course

    private val inProgress = object : InProgressRoundStore {
        var snapshot: RoundSnapshot? = null
        override suspend fun save(snapshot: RoundSnapshot) { this.snapshot = snapshot }
        override suspend fun load() = snapshot
        override suspend fun clear() { snapshot = null }
    }

    private val imageryDeletedFor = mutableListOf<Long>()

    private fun createSession(scope: CoroutineScope) = RoundSession(
        context = mockk(relaxed = true),
        scope = scope,
        courseRepository = object : CourseRepository {
            override suspend fun courses() = listOfNotNull(courseOnWatch).map { CourseSummary(it.osmId, it.name ?: "", it.holes.size) }
            override suspend fun course(osmId: Long) = courseOnWatch?.takeIf { it.osmId == osmId }
            override suspend fun save(course: Course) { courseOnWatch = course }
            override suspend fun delete(osmId: Long) { if (courseOnWatch?.osmId == osmId) courseOnWatch = null }
        },
        imageryRepository = object : ImageryRepository {
            override suspend fun forHole(courseId: Long, holeRef: Int) = null
            override suspend fun has(courseId: Long, holeRef: Int) = false
            override suspend fun save(courseId: Long, holeRef: Int, jpeg: ByteArray, boundsJson: String) = Unit
            override suspend fun deleteCourse(courseId: Long) { imageryDeletedFor += courseId }
            override val saved = MutableSharedFlow<Pair<Long, Int>>()
        },
        roundRepository = object : RoundRepository {
            override suspend fun save(round: Round) { savedRounds += round }
            override suspend fun get(id: String) = savedRounds.firstOrNull { it.id == id }
            override suspend fun all() = savedRounds.toList()
        },
        inProgressStore = inProgress,
        locationSource = object : LocationSource { override fun locations() = locations },
        swingSource = object : SwingSource { override fun swings() = swings },
        haptics = mockk(relaxed = true),
        phoneSync = object : PhoneSync { override suspend fun sendRoundCopy(copy: RoundSnapshot) { sentToPhone += copy }; override suspend fun sendExercise(summary: ExerciseSummary) = Unit },
        exerciseRecorder = object : ExerciseRecorder { override suspend fun start(roundId: String) = Unit; override suspend fun finish() = Unit; override suspend fun abandon() = Unit },
        watchSettings = object : WatchSettingsRepository { override val settings: Flow<WatchSettings> = watchSettings; override suspend fun save(settings: WatchSettings) = Unit },
    )

    private fun fix(position: LatLng) = PlayerLocation(position, accuracyMeters = 4f, timestampMs = System.currentTimeMillis() - 10_000L) // standing there for a while

    /** A round the phone started, as a copy the watch receives. */
    private fun phoneRound(roundId: String = "r1", startedAtMs: Long = 1_000L): RoundState =
        RoundMerge.revised(RoundEngine.start(course, 1, roundId, startedAtMs), Device.Phone, nowMs = startedAtMs)

    private fun copyOf(state: RoundState) = RoundEngine.snapshot(state)

    /** The phone makes another change to [state] after seeing every revision up to [after]. */
    private fun phoneChange(state: RoundState, after: Long = 0L, change: (RoundState) -> RoundState): RoundState =
        RoundMerge.revised(change(state), Device.Phone, nowMs = 5_000L, seenRevision = maxOf(after, state.revisionInfo.revision))

    @Test
    fun followsTheRoundThePhoneStarts() = runTest(dispatcher) {
        val session = createSession(backgroundScope)

        session.onPhoneCopy(copyOf(phoneRound()))

        val round = session.state.value.round!!
        assertThat(round.roundId).isEqualTo("r1")
        assertThat(round.currentHole.ref).isEqualTo(1)
        assertThat(inProgress.snapshot?.roundId).isEqualTo("r1")
        // Following adds nothing the phone doesn't already have, so nothing goes back.
        assertThat(sentToPhone).isEmpty()
    }

    @Test
    fun theSwingSensorRunsOnlyWhenASwingCouldStartAShot() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.onPhoneCopy(copyOf(phoneRound()))
        // Nothing says where the player is yet, so a swing could count.
        assertThat(swings.subscriptionCount.value).isEqualTo(1)

        // Walking to the tee of a hole with no shot yet: no swing can start a shot.
        locations.emit(fix(north(tee, 150.0)))
        assertThat(swings.subscriptionCount.value).isEqualTo(0)

        // At the tee, it comes back on.
        locations.emit(fix(tee))
        assertThat(swings.subscriptionCount.value).isEqualTo(1)
    }

    @Test
    fun recordingAllSensorsKeepsTheSwingSensorRunningButDropsItsSwings() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.onPhoneCopy(copyOf(phoneRound()))
        locations.emit(fix(north(tee, 150.0)))
        assertThat(swings.subscriptionCount.value).isEqualTo(0)

        watchSettings.value = WatchSettings(recordAllSensors = true)
        assertThat(swings.subscriptionCount.value).isEqualTo(1)
        // A swing while walking to the tee can't start a shot, whatever the sensor sees.
        swings.emit(SwingEvent(System.currentTimeMillis(), 1_800.0, 500))
        assertThat(session.state.value.tracking.pendingSwings).isEmpty()

        // Turned off again, it goes back to saving battery.
        watchSettings.value = WatchSettings(recordAllSensors = false)
        assertThat(swings.subscriptionCount.value).isEqualTo(0)
    }

    @Test
    fun waitsForTheCourseThenFollowsTheRound() = runTest(dispatcher) {
        courseOnWatch = null
        val session = createSession(backgroundScope)

        session.onPhoneCopy(copyOf(phoneRound()))
        assertThat(session.state.value.round).isNull()

        courseOnWatch = course
        session.onCourseSaved(7L)

        assertThat(session.state.value.round?.roundId).isEqualTo("r1")
    }

    @Test
    fun aCourseThatArrivesForAnotherRoundDoesNotStartTheWaitingRound() = runTest(dispatcher) {
        courseOnWatch = null
        val session = createSession(backgroundScope)
        session.onPhoneCopy(copyOf(phoneRound()))

        courseOnWatch = course
        session.onCourseSaved(99L)

        assertThat(session.state.value.round).isNull()
    }

    @Test
    fun aPhoneCopyThatIsFurtherAlongReplacesTheWatchsState() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val started = phoneRound()
        session.onPhoneCopy(copyOf(started))

        val nextHole = phoneChange(started) { RoundEngine.finishHole(it, putts = 2) }
        session.onPhoneCopy(copyOf(nextHole))

        assertThat(session.state.value.round?.currentHole?.ref).isEqualTo(2)
    }

    @Test
    fun aChangeOnTheWatchGoesToThePhoneAsANewRevision() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val started = phoneRound()
        session.onPhoneCopy(copyOf(started))
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 900.0, 700))

        session.confirmShot("driver", ShotRating.Good)

        val sent = sentToPhone.last()
        assertThat(sent.shots.map { it.clubId }).containsExactly("driver")
        assertThat(sent.revisionInfo.editedBy).isEqualTo(Device.Watch)
        assertThat(sent.revisionInfo.revision).isGreaterThan(started.revisionInfo.revision)
    }

    @Test
    fun aChangeAfterSeeingAHighPhoneRevisionCountsAsNewer() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        // The phone's copy is at revision 40.
        val started = RoundMerge.revised(phoneRound(), Device.Phone, nowMs = 2_000L, seenRevision = 39)
        session.onPhoneCopy(copyOf(started))
        locations.emit(fix(tee))

        session.finishHole(putts = 2)

        assertThat(sentToPhone.last().revisionInfo.revision).isGreaterThan(40)
    }

    @Test
    fun movingWithoutChangingTheRoundSendsNothing() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.onPhoneCopy(copyOf(phoneRound()))

        locations.emit(fix(tee))
        locations.emit(fix(north(tee, 20.0)))

        assertThat(sentToPhone).isEmpty()
        assertThat(session.state.value.tracking.position).isEqualTo(north(tee, 20.0))
    }

    @Test
    fun endingTheRoundOnThePhoneFinishesItHere() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val started = phoneRound()
        session.onPhoneCopy(copyOf(started))

        val ended = phoneChange(started) { RoundEngine.endRound(it) }
        session.onPhoneCopy(copyOf(ended))

        assertThat(session.state.value.finishedRoundId).isEqualTo("r1")
        assertThat(session.state.value.round).isNull()
        assertThat(savedRounds.map { it.id }).containsExactly("r1")
        assertThat(inProgress.snapshot).isNull()
    }

    @Test
    fun aCopyOfARoundThatIsAlreadyFinishedIsIgnored() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val started = phoneRound()
        savedRounds += RoundEngine.toRound(started, finishedAtMs = 2_000L)

        session.onPhoneCopy(copyOf(started))

        assertThat(session.state.value.round).isNull()
    }

    @Test
    fun aCompleteCopyDoesNotStartARound() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val ended = phoneChange(phoneRound()) { RoundEngine.endRound(it) }

        session.onPhoneCopy(copyOf(ended))

        assertThat(session.state.value.round).isNull()
        assertThat(savedRounds).isEmpty()
    }

    @Test
    fun aNewerRoundFromThePhoneReplacesAnOlderOneHere() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.onPhoneCopy(copyOf(phoneRound(roundId = "old", startedAtMs = 1_000L)))

        session.onPhoneCopy(copyOf(phoneRound(roundId = "new", startedAtMs = 9_000L)))

        assertThat(session.state.value.round?.roundId).isEqualTo("new")
        // The replaced round is dropped, not saved as a finished round.
        assertThat(savedRounds).isEmpty()
    }

    @Test
    fun anOlderRoundFromThePhoneIsIgnoredWhileAnotherIsUnderWay() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.onPhoneCopy(copyOf(phoneRound(roundId = "current", startedAtMs = 9_000L)))

        session.onPhoneCopy(copyOf(phoneRound(roundId = "stale", startedAtMs = 1_000L)))

        assertThat(session.state.value.round?.roundId).isEqualTo("current")
    }

    @Test
    fun theRoundResumesFromStorageWithItsRevision() = runTest(dispatcher) {
        val first = createSession(backgroundScope)
        val started = RoundMerge.revised(phoneRound(), Device.Phone, nowMs = 2_000L, seenRevision = 4)
        first.onPhoneCopy(copyOf(started))

        val second = createSession(backgroundScope)
        assertThat(second.resume()).isTrue()

        assertThat(second.state.value.round?.revisionInfo).isEqualTo(started.revisionInfo)
    }

    @Test
    fun theWatchForgetsTheCourseWhenTheRoundEnds() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val started = phoneRound()
        session.onPhoneCopy(copyOf(started))
        assertThat(courseOnWatch).isNotNull()

        session.onPhoneCopy(copyOf(phoneChange(started) { RoundEngine.endRound(it) }))

        assertThat(courseOnWatch).isNull()
        assertThat(imageryDeletedFor).containsExactly(course.osmId)
    }

    @Test
    fun theWatchKeepsTheCourseWhileTheRoundIsInProgress() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.onPhoneCopy(copyOf(phoneRound()))

        assertThat(courseOnWatch).isNotNull()
        assertThat(imageryDeletedFor).isEmpty()
    }
}
