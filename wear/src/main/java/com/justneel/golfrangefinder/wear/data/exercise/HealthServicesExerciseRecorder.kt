package com.justneel.golfrangefinder.wear.data.exercise

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseTrackedStatus
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import com.justneel.golfrangefinder.shared.exercise.ExerciseAccumulator
import com.justneel.golfrangefinder.wear.debug.DebugLog
import com.justneel.golfrangefinder.wear.sync.PhoneSync
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.guava.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Records with Health Services' exercise client, which is what lets the watch's sensors run at the rate an exercise
 * needs. The app's foreground service keeps the process alive meanwhile ([com.justneel.golfrangefinder.wear.service.RoundTrackingService]).
 * GPS is off here, because the round already reads the location itself.
 */
@Singleton
class HealthServicesExerciseRecorder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val phoneSync: PhoneSync,
    private val results: ExerciseResults,
) : ExerciseRecorder {
    private val client = HealthServices.getClient(context).exerciseClient
    private var active: Recording? = null

    private class Recording(val roundId: String, val accumulator: ExerciseAccumulator, val callback: ExerciseUpdateCallback)

    override suspend fun start(roundId: String) {
        if (active?.roundId == roundId) return
        abandon()
        val result = runCatching { begin(roundId) }
        DebugLog.log("Watch exercise") { "start for ${roundId.take(8)}: " + result.fold({ "recording ${active?.roundId?.take(8)}" }, { "failed: $it" }) }
    }

    private suspend fun begin(roundId: String) {
        val status = client.getCurrentExerciseInfoAsync().await().exerciseTrackedStatus
        if (status == ExerciseTrackedStatus.OTHER_APP_IN_PROGRESS) {
            DebugLog.log("Watch exercise") { "another app is recording an exercise, so this round isn't recorded" }
            return
        }
        val bootInstant = java.time.Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())
        val accumulator = ExerciseAccumulator(roundId, startedAtMs = System.currentTimeMillis())
        val callback = object : ExerciseUpdateCallback {
            override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
                update.latestMetrics.getData(DataType.HEART_RATE_BPM).forEach {
                    accumulator.addHeartRate(it.getTimeInstant(bootInstant).toEpochMilli(), it.value.toInt())
                }
                accumulator.setTotals(
                    caloriesKcal = update.latestMetrics.getData(DataType.CALORIES_TOTAL)?.total,
                    steps = update.latestMetrics.getData(DataType.STEPS_TOTAL)?.total,
                    distanceMeters = update.latestMetrics.getData(DataType.DISTANCE_TOTAL)?.total,
                )
            }

            override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) = Unit
            override fun onRegistered() = Unit
            override fun onRegistrationFailed(throwable: Throwable) {
                DebugLog.log("Watch exercise") { "update callback failed: $throwable" }
            }

            override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) = Unit
        }
        client.setUpdateCallback(callback)
        if (status != ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS) {
            // After the process was killed, the exercise is still running in Health Services. Then only the callback is reattached.
            client.startExerciseAsync(configuration()).await()
        }
        active = Recording(roundId, accumulator, callback)
    }

    private suspend fun configuration(): ExerciseConfig {
        val supported = client.getCapabilitiesAsync().await().getExerciseTypeCapabilities(ExerciseType.GOLF).supportedDataTypes
        val wanted = buildSet {
            if (granted(heartRatePermission)) add(DataType.HEART_RATE_BPM)
            add(DataType.CALORIES_TOTAL)
            if (granted(Manifest.permission.ACTIVITY_RECOGNITION)) {
                add(DataType.STEPS_TOTAL)
                add(DataType.DISTANCE_TOTAL)
            }
        }
        return ExerciseConfig.builder(ExerciseType.GOLF)
            .setDataTypes(wanted.filter { it in supported }.toSet())
            .setIsAutoPauseAndResumeEnabled(false)
            .setIsGpsEnabled(false)
            .build()
    }

    override suspend fun finish() {
        val recording = active ?: return
        active = null
        val result = runCatching {
            runCatching { client.endExerciseAsync().await() }
            client.clearUpdateCallbackAsync(recording.callback).await()
            val summary = recording.accumulator.summary(System.currentTimeMillis())
            // Kept for the round's summary on the watch, even if the phone is out of reach.
            results.save(summary)
            phoneSync.sendExercise(summary)
        }
        DebugLog.log("Watch exercise") { "finished ${recording.roundId.take(8)}: " + result.fold({ "sent to the phone" }, { "failed: $it" }) }
    }

    override suspend fun abandon() {
        val recording = active ?: return
        active = null
        runCatching {
            client.endExerciseAsync().await()
            client.clearUpdateCallbackAsync(recording.callback).await()
        }
        DebugLog.log("Watch exercise") { "dropped ${recording.roundId.take(8)}" }
    }

    private fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        /** Wear OS 6 replaced the body sensors permission with this one for heart rate. */
        val heartRatePermission: String
            get() = if (Build.VERSION.SDK_INT >= 36) "android.permission.health.READ_HEART_RATE" else Manifest.permission.BODY_SENSORS

        /** What the watch asks for, besides location, when the player turns the setting on. */
        val permissions: List<String> get() = listOf(heartRatePermission, Manifest.permission.ACTIVITY_RECOGNITION)
    }
}
