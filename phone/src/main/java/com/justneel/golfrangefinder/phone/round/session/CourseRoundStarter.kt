package com.justneel.golfrangefinder.phone.round.session

import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.shared.scorecard.Tee
import javax.inject.Inject

/**
 * Starts a round on a course in one step. The player never sees the download: if the phone doesn't have the
 * course yet, it's downloaded first. The round starts on the first hole, from the default tee.
 *
 * The phone keeps the [MAX_SAVED_COURSES] courses played most recently. Once a round starts, the older ones, and their
 * images, are deleted.
 */
class CourseRoundStarter @Inject constructor(
    private val courseRepository: CourseRepository,
    private val roundSession: RoundSession,
    private val roundRepository: RoundRepository,
) {
    /**
     * The tees the player can choose from, downloading the course first if the phone doesn't have it. Empty when the
     * course has no scorecard.
     * @throws RoundInProgressException if a round is already under way.
     */
    suspend fun tees(courseId: Long): List<Tee> {
        if (roundSession.state.value.round != null) throw RoundInProgressException()
        val course = courseRepository.get(courseId) ?: courseRepository.download(courseId)
        return course.scorecard?.tees.orEmpty()
    }

    /**
     * Starts the round from [teeId], or from the usual default tee when it's null. The tee stays the same for the round.
     * @throws RoundInProgressException if a round is already under way.
     */
    suspend fun start(courseId: Long, teeId: String? = null) {
        val course = courseRepository.get(courseId) ?: courseRepository.download(courseId)
        // The first tee that isn't the women's set is the usual default.
        val tee = teeId ?: course.scorecard?.tees?.let { tees -> (tees.firstOrNull { it.gender != "w" } ?: tees.firstOrNull())?.id }
        roundSession.start(course.osmId, course.holes.minOf { it.ref }, tee)
        deleteOldCourses(playing = course.osmId)
    }

    /** Cleaning up never fails the round, so an error here is dropped. The next round tries again. */
    private suspend fun deleteOldCourses(playing: Long) {
        runCatching {
            val keep = (listOf(playing) + roundRepository.all().sortedByDescending { it.startedAtMs }.map { it.courseId })
                .distinct().take(MAX_SAVED_COURSES).toSet()
            courseRepository.savedCourses().map { it.osmId }.filterNot { it in keep }.forEach { courseRepository.delete(it) }
        }
    }

    companion object {
        /** How many courses stay on the phone: the one being played and the ones before it. */
        const val MAX_SAVED_COURSES = 3
    }
}
