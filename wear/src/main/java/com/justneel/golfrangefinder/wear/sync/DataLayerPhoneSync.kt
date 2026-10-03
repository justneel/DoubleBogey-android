package com.justneel.golfrangefinder.wear.sync

import android.content.Context
import com.justneel.golfrangefinder.datalayer.sendJson
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.RoundJson
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class DataLayerPhoneSync @Inject constructor(
    @ApplicationContext private val context: Context,
) : PhoneSync {
    override suspend fun sendRound(round: Round) {
        // Sending is best effort. The round is already saved on the watch.
        runCatching { sendJson(context, SyncPaths.round(round.id), RoundJson.encode(round)) }
    }
}
