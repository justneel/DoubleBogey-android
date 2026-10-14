package com.justneel.golfrangefinder.phone.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

class HealthConnectExerciseWriter @Inject constructor(
    @ApplicationContext private val context: Context,
) : ExerciseWriter {
    override fun isAvailable() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    override suspend fun hasPermissions(): Boolean =
        isAvailable() && HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions().containsAll(PERMISSIONS)

    override suspend fun write(summary: ExerciseSummary) {
        val records = recordsFor(summary)
        if (records.isEmpty()) return
        HealthConnectClient.getOrCreate(context).insertRecords(records)
    }

    companion object {
        /** What the player is asked to allow. Each is a write permission, because the app never reads health data. */
        val PERMISSIONS = setOf(
            HealthPermission.getWritePermission(ExerciseSessionRecord::class),
            HealthPermission.getWritePermission(HeartRateRecord::class),
            HealthPermission.getWritePermission(TotalCaloriesBurnedRecord::class),
            HealthPermission.getWritePermission(StepsRecord::class),
            HealthPermission.getWritePermission(DistanceRecord::class),
        )

        /**
         * The Health Connect records for a round. Each has a client record ID made from the round, so writing a round
         * twice replaces its records. A total the watch didn't measure is left out, and so is a round with no length.
         */
        internal fun recordsFor(summary: ExerciseSummary): List<Record> {
            val start = Instant.ofEpochMilli(summary.startedAtMs)
            val end = Instant.ofEpochMilli(summary.endedAtMs)
            if (!end.isAfter(start)) return emptyList()
            val zone = ZoneId.systemDefault().rules
            val startOffset = zone.getOffset(start)
            val endOffset = zone.getOffset(end)
            fun metadata(kind: String) = Metadata.activelyRecorded(Device(type = Device.TYPE_WATCH), clientRecordId = "golf-${summary.roundId}-$kind")

            return buildList {
                add(
                    ExerciseSessionRecord(
                        startTime = start, startZoneOffset = startOffset, endTime = end, endZoneOffset = endOffset,
                        metadata = metadata("session"), exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_GOLF, title = "Golf",
                    ),
                )
                val samples = summary.heartRates
                    .filter { it.timeMs in summary.startedAtMs..summary.endedAtMs }
                    .map { HeartRateRecord.Sample(Instant.ofEpochMilli(it.timeMs), it.bpm.toLong()) }
                if (samples.isNotEmpty()) {
                    add(HeartRateRecord(start, startOffset, end, endOffset, samples, metadata("heart-rate")))
                }
                summary.caloriesKcal?.takeIf { it > 0 }?.let {
                    add(TotalCaloriesBurnedRecord(start, startOffset, end, endOffset, Energy.kilocalories(it), metadata("calories")))
                }
                summary.steps?.takeIf { it > 0 }?.let {
                    add(StepsRecord(start, startOffset, end, endOffset, it, metadata("steps")))
                }
                summary.distanceMeters?.takeIf { it > 0 }?.let {
                    add(DistanceRecord(start, startOffset, end, endOffset, Length.meters(it), metadata("distance")))
                }
            }
        }
    }
}
