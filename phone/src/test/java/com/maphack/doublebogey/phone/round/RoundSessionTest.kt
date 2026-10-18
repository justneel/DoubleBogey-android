package com.maphack.doublebogey.phone.round

import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.phone.data.bag.ClubBagRepository
import com.maphack.doublebogey.phone.data.course.CourseRepository
import com.maphack.doublebogey.phone.data.imagery.CourseImagery
import com.maphack.doublebogey.phone.data.imagery.ReadyImagery
import com.maphack.doublebogey.phone.data.imagery.StoredImagery
import com.maphack.doublebogey.holemap.HoleImagery
import com.maphack.doublebogey.phone.data.round.InProgressRoundStore
import com.maphack.doublebogey.phone.data.round.RoundRepository
import com.maphack.doublebogey.phone.round.session.RoundInProgressException
import com.maphack.doublebogey.phone.round.session.RoundSession
import com.maphack.doublebogey.phone.sync.WatchLauncher
import com.maphack.doublebogey.phone.sync.WatchSync
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.imagery.ImageBounds
import com.maphack.doublebogey.shared.model.Course
import com.maphack.doublebogey.shared.model.Hole
import com.maphack.doublebogey.shared.round.Device
import com.maphack.doublebogey.shared.round.Round
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.shared.round.RoundMerge
import com.maphack.doublebogey.shared.round.RoundSnapshot
import com.maphack.doublebogey.shared.round.RoundState
import io.mockk.coEvery
import com.maphack.doublebogey.phone.sync.ClubDistancesFeed
import com.maphack.doublebogey.shared.round.Shot
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import com.maphack.doublebogey.phone.data.settings.AppSettings
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** How the phone starts a round, sends it to the watch, and takes in the watch's copy. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoundSessionTest {
    private val tee = LatLng(37.98, -122.06)
    private fun north(p: LatLng, meters: Double) = LatLng(p.lat + meters / 111_195.0, p.lon)

    private fun hole(ref: Int): Hole {
        val green = north(tee, 300.0)
        return Hole(
            ref = ref,
            line = listOf(tee, green),
            green = listOf(
                green.copy(lon = green.lon - 0.0001), green.copy(lon = green.lon + 0.0001),
                north(green, 15.0).copy(lon = green.lon + 0.0001), north(green, 15.0).copy(lon = green.lon - 0.0001),
            ),
        )
    }

    private val course = Course(5L, "Test Course", listOf(hole(1), hole(2)))
    private val dispatcher = UnconfinedTestDispatcher()

    private val events = mutableListOf<String>()
    private val sentCopies = mutableListOf<RoundSnapshot>()
    private val savedRounds = mutableListOf<Round>()
    private var failSync = false

    private val inProgress = object : InProgressRoundStore {
        var snapshot: RoundSnapshot? = null
        override suspend fun save(snapshot: RoundSnapshot) { this.snapshot = snapshot }
        override suspend fun load() = snapshot
        override suspend fun clear() { snapshot = null }
    }

    private val liveShots = mutableListOf<List<Shot>>()
    private val clubDistancesFeed = mockk<ClubDistancesFeed>(relaxed = true) {
        every { setLive(any()) } answers { liveShots += firstArg<List<Shot>>() }
    }

    private val watchSync = object : WatchSync {
        private fun check() { if (failSync) throw RuntimeException("API not available") }
        override suspend fun sendCourse(course: Course) { check(); events += "course:${course.osmId}" }
        override suspend fun sendImagery(courseId: Long, holeRef: Int, jpeg: ByteArray, boundsJson: String) { check(); events += "imagery:$holeRef" }
        override suspend fun sendBag(bag: ClubBag) { check(); events += "bag" }
        override suspend fun sendSettings(settings: com.maphack.doublebogey.shared.settings.WatchSettings) { check(); events += "settings" }
        override suspend fun sendRoundCopy(copy: RoundSnapshot) { check(); events += "copy"; sentCopies += copy }
        override suspend fun deleteRoundCopies() { check(); events += "delete" }
        override suspend fun deleteCourseData() { check(); events += "deleteCourse" }
    }

    /** The tile downloads. A test says which images are complete with `imagery.finish`. */
    private val imagery = object : CourseImagery {
        private val readyFlow = MutableStateFlow(ReadyImagery(null, emptyList()))
        override val ready: StateFlow<ReadyImagery> = readyFlow
        val begun = mutableListOf<Pair<Long, List<Int>>>()
        val ended = mutableListOf<Long>()
        private val buildable = mutableSetOf<Int>()

        override fun begin(course: Course, holeOrder: List<Int>) {
            begun += course.osmId to holeOrder
            readyFlow.value = ReadyImagery(course.osmId, emptyList())
        }

        override suspend fun image(courseId: Long, ref: Int): HoleImagery? = null

        override suspend fun encoded(courseId: Long, ref: Int) =
            if (ref in buildable) StoredImagery(byteArrayOf(1), ImageBounds(0.0, 0.0, 1.0, 1.0, 1, 1), "{}") else null

        override suspend fun end(courseId: Long) {
            ended += courseId
            readyFlow.value = ReadyImagery(null, emptyList())
        }

        /** The images of [refs] are complete. [encodable] is false for one the phone is told is ready but can't build. */
        fun finish(vararg refs: Int, encodable: Boolean = true) {
            if (encodable) buildable += refs.toList()
            readyFlow.value = readyFlow.value.let { it.copy(refs = it.refs + refs.toList()) }
        }
    }

    private val appSettings = MutableStateFlow(AppSettings())

    private val openedOnWatch = mutableListOf<String>()
    private var watchOpenFails = false

    private val watchLauncher = object : WatchLauncher {
        override suspend fun openRound(roundId: String) {
            if (watchOpenFails) throw IllegalStateException("No watch is connected")
            events += "open"
            openedOnWatch += roundId
        }
    }

    private fun createSession(scope: CoroutineScope, playedCourse: Course = course): RoundSession {
        val courses = mockk<CourseRepository>()
        coEvery { courses.get(any()) } answers { playedCourse.takeIf { firstArg<Long>() == it.osmId } }
        return RoundSession(
            scope = scope,
            courseRepository = courses,
            courseImagery = imagery,
            roundRepository = object : RoundRepository {
                override suspend fun save(round: Round) { savedRounds += round }
                override suspend fun get(id: String) = savedRounds.firstOrNull { it.id == id }
                override suspend fun all() = savedRounds.toList()
                override suspend fun delete(id: String) = Unit
            },
            inProgressStore = inProgress,
            clubBagRepository = object : ClubBagRepository {
                override val bag = MutableStateFlow(ClubBag.Default)
                override suspend fun save(bag: ClubBag) = Unit
            },
            watchSync = watchSync,
            watchLauncher = watchLauncher,
            clubDistancesFeed = clubDistancesFeed,
            appSettings = object : AppSettingsRepository {
                override val settings = appSettings
                override suspend fun save(settings: AppSettings) { appSettings.value = settings }
            },
        )
    }

    /** The watch makes a change to [state], having seen every revision up to the one in [state]. */
    private fun watchChange(state: RoundState, change: (RoundState) -> RoundState): RoundState =
        RoundMerge.revised(change(state), Device.Watch, nowMs = 9_000L, seenRevision = state.revisionInfo.revision)

    private fun copyOf(state: RoundState) = RoundEngine.snapshot(state)

    @Test
    fun startSendsTheCourseTheBagAndTheRoundToTheWatchInThatOrder() = runTest(dispatcher) {
        val session = createSession(backgroundScope)

        session.start(5L, startingHole = 2)

        assertThat(events).containsExactly("delete", "deleteCourse", "course:5", "bag", "copy", "open").inOrder()
        val round = session.state.value.round!!
        assertThat(round.currentHole.ref).isEqualTo(2)
        assertThat(sentCopies.single().roundId).isEqualTo(round.roundId)
        assertThat(sentCopies.single().revisionInfo.editedBy).isEqualTo(Device.Phone)
        assertThat(inProgress.snapshot?.roundId).isEqualTo(round.roundId)
        assertThat(session.state.value.watchSyncFailed).isFalse()
    }

    @Test
    fun startingARoundBeginsDownloadingTheTilesStartingWithTheHolesToPlayFirst() = runTest(dispatcher) {
        val fourHoles = Course(5L, "Test Course", (1..4).map { hole(it) })
        val session = createSession(backgroundScope, fourHoles)

        // Starting on hole 3 plays 3, 4, 1, 2.
        session.start(5L, startingHole = 3)

        assertThat(imagery.begun).containsExactly(5L to listOf(3, 4, 1, 2))
        // The round doesn't wait for the tiles: no image went with the course, the bag, and the round.
        assertThat(events).containsExactly("delete", "deleteCourse", "course:5", "bag", "copy", "open").inOrder()
    }

    @Test
    fun eachImageGoesToTheWatchOnceItsTilesAreSaved() = runTest(dispatcher) {
        val fourHoles = Course(5L, "Test Course", (1..4).map { hole(it) })
        val session = createSession(backgroundScope, fourHoles)
        session.start(5L, startingHole = 3)

        imagery.finish(3, 4)
        assertThat(events.filter { it.startsWith("imagery") }).containsExactly("imagery:3", "imagery:4").inOrder()

        // The image of the whole course is number 0. The two that went already don't go again.
        imagery.finish(0, 1)
        assertThat(events.filter { it.startsWith("imagery") }).containsExactly("imagery:3", "imagery:4", "imagery:0", "imagery:1").inOrder()
        assertThat(session.state.value.watchSyncFailed).isFalse()
    }

    @Test
    fun turningAerialImagesOnOrOffRestartsTheDownloadsOfTheRoundInProgress() = runTest(dispatcher) {
        val fourHoles = Course(5L, "Test Course", (1..4).map { hole(it) })
        val session = createSession(backgroundScope, fourHoles)
        session.start(5L, startingHole = 3)
        imagery.finish(3)
        assertThat(imagery.begun).hasSize(1)

        // Off: the downloads begin again, and the setting makes them download nothing, so every map falls back to shapes.
        appSettings.value = AppSettings(aerialImagery = false)
        assertThat(imagery.begun).hasSize(2)
        assertThat(imagery.begun.last()).isEqualTo(5L to listOf(3, 4, 1, 2))
        assertThat(imagery.ready.value.refs).isEmpty()

        // On: the images are downloaded and sent to the watch as they finish.
        appSettings.value = AppSettings(aerialImagery = true)
        assertThat(imagery.begun).hasSize(3)
        imagery.finish(3)
        assertThat(events.filter { it.startsWith("imagery") }).contains("imagery:3")
    }

    @Test
    fun anImageThePhoneCantBuildIsSkipped() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, startingHole = 1)

        imagery.finish(1, encodable = false)
        imagery.finish(2)

        assertThat(events.filter { it.startsWith("imagery") }).containsExactly("imagery:2")
        assertThat(session.state.value.watchSyncFailed).isFalse()
    }

    @Test
    fun aWatchThatCantBeReachedMarksTheSyncAsFailedAndTheRoundGoesOn() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, startingHole = 1)

        failSync = true
        imagery.finish(1)

        assertThat(session.state.value.watchSyncFailed).isTrue()
        assertThat(session.state.value.round).isNotNull()
    }

    @Test
    fun theTilesAreDeletedWhenTheRoundEnds() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, startingHole = 1)
        session.finishHole(putts = 2)
        assertThat(imagery.ended).isEmpty()

        session.endRound()

        assertThat(imagery.ended).containsExactly(5L)
    }

    @Test
    fun theTilesAreDeletedWhenTheRoundIsDiscarded() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, startingHole = 1)

        session.discardRound()

        assertThat(imagery.ended).containsExactly(5L)
    }

    @Test
    fun resumingARoundDownloadsTheTilesAgainFromTheHoleBeingPlayed() = runTest(dispatcher) {
        val fourHoles = Course(5L, "Test Course", (1..4).map { hole(it) })
        createSession(backgroundScope, fourHoles).apply {
            start(5L, startingHole = 1)
            finishHole(putts = 2)
        }
        imagery.begun.clear()
        imagery.end(5L)

        // A new session is what the app has after it was closed and opened again.
        assertThat(createSession(backgroundScope, fourHoles).resume()).isTrue()

        assertThat(imagery.begun).containsExactly(5L to listOf(2, 3, 4, 1))
    }

    @Test
    fun startingARoundOpensTheWatchAppOnItAfterTheRoundIsSent() = runTest(dispatcher) {
        val session = createSession(backgroundScope)

        session.start(5L, startingHole = 1)

        assertThat(openedOnWatch).containsExactly(session.state.value.round!!.roundId)
        assertThat(events.indexOf("open")).isGreaterThan(events.indexOf("copy"))
    }

    @Test
    fun aWatchThatCantBeOpenedDoesNotStopTheRound() = runTest(dispatcher) {
        watchOpenFails = true
        val session = createSession(backgroundScope)

        session.start(5L, startingHole = 1)

        assertThat(session.state.value.round).isNotNull()
        assertThat(session.state.value.watchSyncFailed).isFalse()
    }

    @Test
    fun startsEvenWhenTheWatchCantBeReached() = runTest(dispatcher) {
        failSync = true
        val session = createSession(backgroundScope)

        session.start(5L, startingHole = 1)

        assertThat(session.state.value.round).isNotNull()
        assertThat(session.state.value.watchSyncFailed).isTrue()
        assertThat(inProgress.snapshot).isNotNull()
    }

    @Test
    fun aSecondStartIsRefusedWhileARoundIsUnderWay() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)

        val error = runCatching { session.start(5L, 1) }.exceptionOrNull()

        assertThat(error).isInstanceOf(RoundInProgressException::class.java)
    }

    @Test
    fun aRoundSavedOnThePhoneBlocksAStartAndCanBeResumed() = runTest(dispatcher) {
        createSession(backgroundScope).start(5L, 1)

        // The app is restarted. A new session finds the saved round.
        val restarted = createSession(backgroundScope)
        assertThat(runCatching { restarted.start(5L, 1) }.exceptionOrNull()).isInstanceOf(RoundInProgressException::class.java)
        assertThat(restarted.resume()).isTrue()
        assertThat(restarted.state.value.round?.roundId).isEqualTo(inProgress.snapshot?.roundId)
    }

    @Test
    fun resumingARoundAfterTheAppWasClosedSendsItToTheWatchAgainAndOpensTheWatchApp() = runTest(dispatcher) {
        createSession(backgroundScope).start(5L, 1)
        events.clear()
        openedOnWatch.clear()

        // The app is closed and opened again, and the player resumes the round.
        val restarted = createSession(backgroundScope)
        assertThat(restarted.resume()).isTrue()

        // Nothing is deleted, so the watch keeps its own copy. The watch gets the course, the bag, and the round.
        // The watch waits for its course before it follows a round, so the order of the copy and the course doesn't matter.
        assertThat(events).containsAtLeast("course:5", "bag", "copy", "open")
        assertThat(events).doesNotContain("delete")
        assertThat(events).doesNotContain("deleteCourse")
        assertThat(openedOnWatch).hasSize(1)
    }

    @Test
    fun resumingAgainInTheSameRunDoesNotSendEverythingAgain() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        events.clear()

        session.resume()
        session.resume()

        assertThat(events).doesNotContain("course:5")
    }

    @Test
    fun aChangeOnThePhoneGoesToTheWatchAsANewRevision() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        val firstRevision = sentCopies.last().revisionInfo.revision

        session.addShot("7i", com.maphack.doublebogey.shared.round.ShotRating.Good, tee, 1_000L)

        assertThat(sentCopies.last().shots).hasSize(1)
        assertThat(sentCopies.last().revisionInfo.revision).isGreaterThan(firstRevision)
    }

    @Test
    fun aShotCountsTowardTheWatchsClubDistancesAtOnce() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        assertThat(liveShots.last()).isEmpty()

        session.addShot("7i", com.maphack.doublebogey.shared.round.ShotRating.Good, tee, 1_000L)

        assertThat(liveShots.last().map { it.clubId }).containsExactly("7i")
    }

    @Test
    fun theWatchsCopyWinsWhenItIsFurtherAlongAndIsNotSentBack() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        val sentBefore = sentCopies.size

        val onTheWatch = watchChange(session.state.value.round!!) { RoundEngine.finishHole(it, putts = 2) }
        session.onWatchCopy(copyOf(onTheWatch))

        assertThat(session.state.value.round?.currentHole?.ref).isEqualTo(2)
        assertThat(sentCopies).hasSize(sentBefore)
    }

    @Test
    fun aChangeAfterSeeingTheWatchsRevisionCountsAsNewer() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        val started = session.state.value.round!!
        // The phone moves ahead. The watch's copy is behind but has a high revision, so the phone keeps its own state.
        session.finishHole(putts = 2)
        val watchBehindWithHighRevision = RoundMerge.revised(started, Device.Watch, nowMs = 3_000L, seenRevision = 39)
        session.onWatchCopy(copyOf(watchBehindWithHighRevision))
        assertThat(session.state.value.round?.currentHole?.ref).isEqualTo(2)

        session.finishHole(putts = 2)

        assertThat(sentCopies.last().revisionInfo.revision).isGreaterThan(40)
    }

    @Test
    fun thePhonesPositionIsKeptButNeitherSavedNorSent() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        val sentBefore = sentCopies.size
        val savedBefore = inProgress.snapshot

        session.onPosition(tee)

        assertThat(session.state.value.tracking.position).isEqualTo(tee)
        assertThat(sentCopies).hasSize(sentBefore)
        assertThat(inProgress.snapshot).isEqualTo(savedBefore)
    }

    @Test
    fun thePhoneNoticesTheGreenFromItsOwnGpsWithoutChangingTheRound() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        session.addShot("7i", com.maphack.doublebogey.shared.round.ShotRating.Good, tee, 1_000L)
        val sentBefore = sentCopies.size
        val green = session.state.value.round!!.currentHole.line.last()

        session.onPosition(green)

        assertThat(session.state.value.tracking.onGreen).isTrue()
        // What the phone tracks stays on the phone, so nothing about the green is sent.
        assertThat(sentCopies.last().shots.single().distanceYards).isNotNull()
        assertThat(sentCopies.size).isAtMost(sentBefore + 1)
    }

    @Test
    fun aShotAddedByHandIsASavedShotWithItsClub() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        session.onPosition(tee)

        session.addShot("7i", com.maphack.doublebogey.shared.round.ShotRating.Good, tee, 1_000L)

        val round = session.state.value.round
        assertThat(session.state.value.tracking.pendingSwings).isEmpty()
        assertThat(round?.shots?.single()?.from).isEqualTo(tee)
        assertThat(round?.shots?.single()?.clubId).isEqualTo("7i")
    }

    @Test
    fun aWatchCopyOfARoundThePhoneDoesNotHaveDoesNotBringItBack() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        // The phone discarded this round. The watch's last copy of it is still on the Data Layer.
        val oldWatchCopy = RoundMerge.revised(RoundEngine.start(course, 1, "discarded-round", 1_000L), Device.Watch, nowMs = 1_000L)

        session.onWatchCopy(copyOf(oldWatchCopy))

        assertThat(session.state.value.round).isNull()
        assertThat(inProgress.snapshot).isNull()
        assertThat(sentCopies).isEmpty()
    }

    @Test
    fun ignoresACopyOfARoundThatIsAlreadyInTheHistory() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val onTheWatch = RoundMerge.revised(RoundEngine.start(course, 1, "done", 1_000L), Device.Watch, nowMs = 1_000L)
        savedRounds += RoundEngine.toRound(onTheWatch, finishedAtMs = 2_000L)

        session.onWatchCopy(copyOf(onTheWatch))

        assertThat(session.state.value.round).isNull()
    }

    @Test
    fun ignoresACopyOfAnotherRoundWhileOneIsUnderWay() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        val current = session.state.value.round!!.roundId
        val other = RoundMerge.revised(RoundEngine.start(course, 1, "other", 99_000L), Device.Watch, nowMs = 99_000L, seenRevision = 50)

        session.onWatchCopy(copyOf(other))

        assertThat(session.state.value.round?.roundId).isEqualTo(current)
    }

    @Test
    fun theWatchEndingTheRoundSavesItToTheHistory() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        session.markOnGreen()
        session.finishHole(putts = 2)
        val state = session.state.value.round!!

        val ended = watchChange(state) { RoundEngine.endRound(it) }
        session.onWatchCopy(copyOf(ended))

        assertThat(savedRounds).hasSize(1)
        assertThat(savedRounds.single().holes.map { it.putts }).containsExactly(2)
        assertThat(session.state.value.round).isNull()
        assertThat(session.state.value.finishedRoundId).isEqualTo(savedRounds.single().id)
        assertThat(inProgress.snapshot).isNull()
    }

    @Test
    fun finishingTheLastHoleOnThePhoneSavesTheRoundAndTellsTheWatch() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        session.markOnGreen()
        session.finishHole(putts = 2)
        // Walking up to the next tee starts the next hole.
        session.onPosition(course.holes[1].tee)
        session.markOnGreen()
        session.finishHole(putts = 3)

        assertThat(savedRounds.single().totalStrokes).isEqualTo(5)
        assertThat(sentCopies.last().complete).isTrue()
        assertThat(inProgress.snapshot).isNull()
    }

    @Test
    fun endingTheRoundOnThePhoneKeepsScoredHoles() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        session.markOnGreen()
        session.finishHole(putts = 2)

        session.endRound()

        assertThat(savedRounds.single().holes).hasSize(1)
        assertThat(sentCopies.last().complete).isTrue()
    }

    @Test
    fun discardingTheRoundDropsItWithoutSavingIt() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        session.markOnGreen()
        session.finishHole(putts = 2)

        session.discardRound()

        assertThat(savedRounds).isEmpty()
        assertThat(inProgress.snapshot).isNull()
        assertThat(session.state.value.round).isNull()
        assertThat(session.state.value.roundDiscarded).isTrue()
        assertThat(session.state.value.finishedRoundId).isNull()
        // The watch is told the round is over.
        assertThat(sentCopies.last().complete).isTrue()
        assertThat(sentCopies.last().discarded).isTrue()
    }

    @Test
    fun theScreenCanClearADiscardedRound() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        session.discardRound()

        session.acknowledgeFinished()

        assertThat(session.state.value.roundDiscarded).isFalse()
    }

    @Test
    fun endingARoundWithNoScoredHolesSavesNothing() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)

        session.endRound()

        assertThat(savedRounds).isEmpty()
        assertThat(session.state.value.round).isNull()
        assertThat(inProgress.snapshot).isNull()
    }

    @Test
    fun savingAHoleMovesToTheNextHoleAndTellsTheWatch() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        session.start(5L, 1)
        session.markOnGreen()
        session.finishHole(putts = 2)

        assertThat(session.state.value.tracking.onGreen).isFalse()
        assertThat(session.state.value.round?.currentHole?.ref).isEqualTo(2)
        assertThat(sentCopies.last().holeIndex).isEqualTo(1)
        assertThat(sentCopies.last().completedHoles).hasSize(1)
    }
}
