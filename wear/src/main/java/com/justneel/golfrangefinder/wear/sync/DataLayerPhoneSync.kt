package com.justneel.golfrangefinder.wear.sync

import com.justneel.golfrangefinder.shared.round.summary
import com.justneel.golfrangefinder.wear.debug.DebugLog
import android.content.Context
import com.justneel.golfrangefinder.datalayer.sendJson
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import com.justneel.golfrangefinder.shared.round.Device
import com.justneel.golfrangefinder.shared.round.RoundSnapshot
import com.justneel.golfrangefinder.shared.round.RoundSnapshotJson
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class DataLayerPhoneSync @Inject constructor(
    @ApplicationContext private val context: Context,
) : PhoneSync {
    override suspend fun sendRoundCopy(copy: RoundSnapshot) {
        // Sending is best effort. The round is already saved on the watch, and the next change sends it again.
        val result = runCatching { sendJson(context, SyncPaths.roundCopy(copy.roundId, Device.Watch), RoundSnapshotJson.encode(copy)) }
        DebugLog.log("Watch sync") { "sent copy to phone ok=${result.isSuccess} ${copy.summary()}" + (result.exceptionOrNull()?.let { " error=$it" } ?: "") }
    }

    override suspend fun sendExercise(summary: ExerciseSummary) {
        // Unlike a round copy, nothing sends this again, so a failure is thrown for the recorder to log.
        sendJson(context, SyncPaths.exercise(summary.roundId), summary.toJson())
    }
}
