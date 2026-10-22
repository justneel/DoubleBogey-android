package com.maphack.doublebogey.wear.data

import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.shared.club.Club
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.model.Course
import com.maphack.doublebogey.shared.model.Hole
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.wear.data.bag.InMemoryClubBagRepository
import com.maphack.doublebogey.wear.data.course.InMemoryCourseRepository
import com.maphack.doublebogey.wear.data.round.InMemoryInProgressRoundStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The watch stores nothing: what the phone sends is held in memory, and a fresh watch app starts empty. */
class InMemoryRepositoriesTest {
    private val tee = LatLng(37.98, -122.06)
    private fun course(id: Long) = Course(id, "Course $id", listOf(Hole(1, listOf(tee, LatLng(37.9827, -122.06)))))

    @Test
    fun theBagIsTheDefaultUntilThePhoneSendsOneAndThenItIsTheOneSent() = runTest {
        val repository = InMemoryClubBagRepository()
        assertThat(repository.bag.first()).isEqualTo(ClubBag.Default)

        val withSwings = ClubBag(listOf(Club("pw", "Pitching Wedge", "PW", 120).withSwing("Half", 90)))
        repository.save(withSwings)

        assertThat(repository.bag.first()).isEqualTo(withSwings)
        // A new app starts from nothing.
        assertThat(InMemoryClubBagRepository().bag.first()).isEqualTo(ClubBag.Default)
    }

    @Test
    fun coursesComeNewestFirstAndAreForgottenOnRequest() = runTest {
        val repository = InMemoryCourseRepository()
        repository.save(course(1))
        repository.save(course(2))
        repository.save(course(1))

        assertThat(repository.courses().map { it.osmId }).containsExactly(1L, 2L).inOrder()
        assertThat(repository.course(2)?.osmId).isEqualTo(2L)

        repository.delete(2)

        assertThat(repository.course(2)).isNull()
        assertThat(InMemoryCourseRepository().courses()).isEmpty()
    }

    @Test
    fun theRoundInProgressIsHeldUntilItIsCleared() = runTest {
        val store = InMemoryInProgressRoundStore()
        assertThat(store.load()).isNull()

        store.save(RoundEngine.snapshot(RoundEngine.start(course(1), 1, "round-1", 100L)))
        assertThat(store.load()?.roundId).isEqualTo("round-1")

        store.clear()
        assertThat(store.load()).isNull()
    }
}
