package com.justneel.golfrangefinder.phone.sync

import android.content.Context
import com.google.android.gms.wearable.DataItem
import com.justneel.golfrangefinder.datalayer.items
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
) {
    /** Takes in one item the watch sent. Errors are dropped, so one bad item doesn't stop the rest. */
    suspend fun ingest(item: DataItem) {
        val path = item.uri.path ?: return
        if (!SyncPaths.isRoundCopy(path) || SyncPaths.roundCopyDevice(path) != Device.Watch) return
        runCatching {
            val json = readJson(context, item) ?: return
            roundSession.onWatchCopy(RoundSnapshotJson.decode(json))
        }
    }

    /** Takes in the watch's copy that arrived while this app wasn't running. */
    suspend fun ingestExisting() {
        runCatching { items(context, SyncPaths.ROUND_COPIES_PREFIX) }.getOrNull().orEmpty().forEach { ingest(it) }
    }
}
