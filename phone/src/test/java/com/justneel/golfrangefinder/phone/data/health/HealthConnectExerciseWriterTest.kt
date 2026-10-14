package com.justneel.golfrangefinder.phone.data.health

import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import com.justneel.golfrangefinder.shared.exercise.HeartRateSample
import org.junit.Test

class HealthConnectExerciseWriterTest {
    private val summary = ExerciseSummary(
        roundId = "r1", startedAtMs = 1_000_000, endedAtMs = 9_000_000,
        heartRates = listOf(HeartRateSample(1_500_000, 98), HeartRateSample(2_000_000, 104), HeartRateSample(99_000_000, 90)),
        caloriesKcal = 640.0, steps = 12_000, distanceMeters = 9_100.0,
    )

    @Test
    fun aMeasuredRoundBecomesAGolfSessionAndItsTotals() {
        val records = HealthConnectExerciseWriter.recordsFor(summary)

        assertThat(records.map { it::class }).containsExactly(
            ExerciseSessionRecord::class, HeartRateRecord::class, TotalCaloriesBurnedRecord::class, StepsRecord::class, DistanceRecord::class,
        )
        assertThat((records.first() as ExerciseSessionRecord).exerciseType).isEqualTo(ExerciseSessionRecord.EXERCISE_TYPE_GOLF)
    }

    @Test
    fun heartRateSamplesOutsideTheRoundAreLeftOut() {
        val heartRate = HealthConnectExerciseWriter.recordsFor(summary).filterIsInstance<HeartRateRecord>().single()

        assertThat(heartRate.samples.map { it.beatsPerMinute }).containsExactly(98L, 104L).inOrder()
    }

    @Test
    fun totalsTheWatchDidNotMeasureAreLeftOut() {
        val records = HealthConnectExerciseWriter.recordsFor(summary.copy(heartRates = emptyList(), caloriesKcal = null, steps = null, distanceMeters = null))

        assertThat(records.map { it::class }).containsExactly(ExerciseSessionRecord::class)
    }

    @Test
    fun aRoundWithNoLengthWritesNothing() {
        assertThat(HealthConnectExerciseWriter.recordsFor(summary.copy(endedAtMs = summary.startedAtMs))).isEmpty()
    }

    @Test
    fun writingARoundTwiceUsesTheSameRecordIDs() {
        val ids = { HealthConnectExerciseWriter.recordsFor(summary).map { it.metadata.clientRecordId } }

        assertThat(ids()).isEqualTo(ids())
        assertThat(ids().filterNotNull()).hasSize(5)
    }
}
