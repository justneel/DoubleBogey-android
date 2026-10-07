package com.justneel.golfrangefinder.phone.data.imagery

import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.data.settings.AppSettings
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.geo.TileId
import com.justneel.golfrangefinder.shared.imagery.ImageryPlan
import com.justneel.golfrangefinder.shared.imagery.OVERVIEW_IMAGERY_REF
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.Hole
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class TileCourseImageryTest {
    private fun hole(ref: Int): Hole {
        val tee = LatLng(37.980 + ref * 0.003, -122.062)
        return Hole(ref = ref, line = listOf(tee, LatLng(tee.lat + 0.002, tee.lon + 0.001)))
    }

    private val course = Course(5L, "Test Course", (1..4).map(::hole))

    private class MemoryStore : CourseTileStore {
        val tiles = mutableMapOf<Pair<Long, TileId>, ByteArray>()
        override fun has(courseId: Long, tile: TileId) = (courseId to tile) in tiles
        override fun read(courseId: Long, tile: TileId) = tiles[courseId to tile]
        override fun write(courseId: Long, tile: TileId, jpeg: ByteArray) { tiles[courseId to tile] = jpeg }
        override fun delete(courseId: Long) { tiles.keys.removeAll { it.first == courseId } }
        override fun courseIds() = tiles.keys.map { it.first }.distinct()
    }

    private class FakeSource : TileSource {
        override val attribution = "Test"
        val fetched = mutableListOf<TileId>()
        var failures = 0
        var hasNone = emptySet<TileId>()
        override suspend fun fetch(tile: TileId): ByteArray? {
            if (failures > 0) { failures--; throw IOException("offline") }
            fetched += tile
            return if (tile in hasNone) null else byteArrayOf(1)
        }
    }

    private val store = MemoryStore()
    private val source = FakeSource()
    private val settings = MutableStateFlow(AppSettings())

    private fun TestScope.imagery(): TileCourseImagery {
        val courses = mockk<CourseRepository>()
        coEvery { courses.get(5L) } returns course
        return TileCourseImagery(
            courseRepository = courses,
            store = store,
            source = source,
            appSettings = object : AppSettingsRepository {
                override val settings = this@TileCourseImageryTest.settings
                override suspend fun save(settings: AppSettings) { this@TileCourseImageryTest.settings.value = settings }
            },
            // Not the test's background scope: advancing time skips its work, because nothing in the test waits for it.
            scope = TestScope(testScheduler),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
    }

    private fun tilesOf(ref: Int) = ImageryPlan.layout(course, ref)!!.tiles

    @Test
    fun withAerialImageryOffNothingIsFetchedAndNoImageIsReady() = runTest {
        settings.value = AppSettings(aerialImagery = false)
        val imagery = imagery()

        imagery.begin(course, listOf(1, 2, 3, 4))
        advanceUntilIdle()

        assertThat(source.fetched).isEmpty()
        assertThat(imagery.ready.value.refs).isEmpty()
        assertThat(imagery.image(5L, 1)).isNull()
    }

    @Test
    fun savesEveryTileTheRoundNeedsAndMarksEachImageReadyInPlayOrder() = runTest {
        val imagery = imagery()

        imagery.begin(course, listOf(3, 4, 1, 2))
        advanceUntilIdle()

        // The first two holes, then the whole course, then the rest.
        assertThat(imagery.ready.value.courseId).isEqualTo(5L)
        assertThat(imagery.ready.value.refs).containsExactly(3, 4, OVERVIEW_IMAGERY_REF, 1, 2).inOrder()
        listOf(1, 2, 3, 4, OVERVIEW_IMAGERY_REF).forEach { ref -> tilesOf(ref).forEach { assertThat(store.has(5L, it)).isTrue() } }
    }

    @Test
    fun theTilesOfTheFirstHolesAreFetchedBeforeTheOthers() = runTest {
        val imagery = imagery()

        imagery.begin(course, listOf(3, 4, 1, 2))
        advanceUntilIdle()

        val firstHole = tilesOf(3).toSet()
        val lastHole = tilesOf(2).toSet() - tilesOf(3) - tilesOf(4) - tilesOf(1)
        val order = source.fetched
        assertThat(order.indexOfFirst { it in firstHole }).isLessThan(order.indexOfFirst { it in lastHole })
    }

    @Test
    fun aTileAlreadySavedIsNotFetchedAgain() = runTest {
        val imagery = imagery()
        val saved = tilesOf(1).first()
        store.write(5L, saved, byteArrayOf(7))

        imagery.begin(course, listOf(1, 2, 3, 4))
        advanceUntilIdle()

        assertThat(source.fetched).doesNotContain(saved)
        assertThat(store.read(5L, saved)).isEqualTo(byteArrayOf(7))
    }

    @Test
    fun tilesOfAnotherCourseAreDeletedWhenARoundBegins() = runTest {
        val imagery = imagery()
        store.write(99L, TileId(19, 1, 1), byteArrayOf(1))

        imagery.begin(course, listOf(1, 2, 3, 4))
        advanceUntilIdle()

        assertThat(store.courseIds()).containsExactly(5L)
    }

    @Test
    fun tilesThatFailAreTriedAgainAndAnImageIsNotReadyUntilAllItsTilesAreSaved() = runTest {
        val imagery = imagery()
        // Enough failures that the first image's tiles all give up on the first pass.
        source.failures = 10_000

        imagery.begin(course, listOf(1, 2, 3, 4))
        advanceTimeBy(20_000)
        assertThat(imagery.ready.value.refs).isEmpty()
        assertThat(imagery.image(5L, 1)).isNull()

        // The connection comes back: the next pass saves them.
        source.failures = 0
        advanceTimeBy(60_000)
        advanceUntilIdle()

        assertThat(imagery.ready.value.refs).containsExactly(1, 2, OVERVIEW_IMAGERY_REF, 3, 4)
    }

    @Test
    fun aTileTheSourceHasNoImageryForDoesNotHoldUpTheRound() = runTest {
        val imagery = imagery()
        source.hasNone = setOf(tilesOf(1).first())

        imagery.begin(course, listOf(1, 2, 3, 4))
        advanceUntilIdle()

        assertThat(imagery.ready.value.refs).contains(1)
        assertThat(store.has(5L, tilesOf(1).first())).isFalse()
    }

    @Test
    fun endingTheRoundDeletesTheTiles() = runTest {
        val imagery = imagery()
        settings.value = AppSettings(keepCourseTiles = false)
        imagery.begin(course, listOf(1, 2, 3, 4))
        advanceUntilIdle()

        imagery.end(5L)

        assertThat(store.courseIds()).isEmpty()
        assertThat(imagery.ready.value.courseId).isNull()
    }

    @Test
    fun theDebugSettingKeepsTheTilesAfterTheRound() = runTest {
        val imagery = imagery()
        settings.value = AppSettings(keepCourseTiles = true)
        imagery.begin(course, listOf(1, 2, 3, 4))
        advanceUntilIdle()

        imagery.end(5L)

        assertThat(store.courseIds()).containsExactly(5L)
    }
}
