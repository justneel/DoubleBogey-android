package com.justneel.golfrangefinder.phone.sync

import com.justneel.golfrangefinder.phone.debug.DebugLog
import android.content.Context
import com.google.android.gms.wearable.DataItem
import com.justneel.golfrangefinder.datalayer.deleteItems
import com.justneel.golfrangefinder.datalayer.items
import com.justneel.golfrangefinder.phone.data.health.ExerciseResults
import com.justneel.golfrangefinder.phone.data.health.ExerciseWriter
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import com.justneel.golfrangefinder.datalayer.readJson
import com.justneel.golfrangefinder.phone.round.session.RoundSession
import com.justneel.golfrangefinder.shared.round.Device
import com.justneel.golfrangefinder.shared.round.RoundSnapshotJson
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Takes the watch's copy of the round in progress from the Data Layer and hands it to the [RoundSession]. */
@Singleton
class PhoneDataIngester @Inject constructor(
    @ApplicationContext private val context: Context,
    private val roundSession: RoundSession,
    private val exerciseWriter: ExerciseWriter,
    private val exerciseResults: ExerciseResults,
) {
    /** Takes in one item the watch sent. Errors are dropped, so one bad item doesn't stop the rest. */
    suspend fun ingest(item: DataItem) {
        val path = item.uri.path ?: return
        if (SyncPaths.isExercise(path)) return ingestExercise(path, item)
        if (!SyncPaths.isRoundCopy(path) || SyncPaths.roundCopyDevice(path) != Device.Watch) return
        val result = runCatching {
            val json = readJson(context, item) ?: return
            roundSession.onWatchCopy(RoundSnapshotJson.decode(json))
        }
        DebugLog.log("Phone ingest") { "watch round copy $path: " + result.fold({ "taken in" }, { "failed: $it" }) }
    }

    /**
     * Keeps the exercise the watch measured for the round's summary, writes it to Health Connect, then removes it from the Data Layer. If the phone can't
     * write it now (the player hasn't allowed it, or Health Connect is busy), the item stays, and the next start of the
     * app tries again.
     */
    private suspend fun ingestExercise(path: String, item: DataItem) {
        val result = runCatching {
            val summary = ExerciseSummary.fromJson(readJson(context, item) ?: return) ?: error("unreadable exercise")
            // The round's summary shows these numbers whether or not Health Connect takes them.
            exerciseResults.save(summary)
            check(exerciseWriter.isAvailable()) { "Health Connect isn't available" }
            check(exerciseWriter.hasPermissions()) { "Health Connect permission isn't granted" }
            exerciseWriter.write(summary)
            deleteItems(context, path)
        }
        DebugLog.log("Phone ingest") { "watch exercise $path: " + result.fold({ "written to Health Connect" }, { "kept for later: $it" }) }
    }

    /** Takes in the watch's copy that arrived while this app wasn't running. */
    suspend fun ingestExisting() {
        val found = runCatching { items(context, SyncPaths.ROUND_COPIES_PREFIX) + items(context, SyncPaths.EXERCISE_PREFIX) }.getOrNull().orEmpty()
        DebugLog.log("Phone ingest") { "items already on the Data Layer: ${found.map { it.uri.path }}" }
        found.forEach { ingest(it) }
    }
}
