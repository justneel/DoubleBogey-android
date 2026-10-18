package com.maphack.doublebogey.phone.sync

import android.content.Context
import com.maphack.doublebogey.datalayer.sendJson
import com.maphack.doublebogey.phone.debug.DebugLog
import com.maphack.doublebogey.phone.di.ApplicationScope
import com.maphack.doublebogey.shared.round.ClubDistances
import com.maphack.doublebogey.shared.round.Shot
import com.maphack.doublebogey.shared.sync.SyncPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the watch told how far each club goes. The distances come from the shots of every round in the history plus the shots of the
 * round in progress, so a shot counts for the next one. The watch keeps no rounds of its own, and recommends from what this sends.
 *
 * Nothing is sent until the history is known ([setHistory]), so a round's shots alone never stand in for all of them. A send that is
 * replaced before it goes out is skipped, and the Data Layer drops one whose content hasn't changed.
 */
@Singleton
class ClubDistancesFeed @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope scope: CoroutineScope,
) {
    private data class Shots(val history: List<Shot>? = null, val live: List<Shot> = emptyList())

    private val shots = MutableStateFlow(Shots())

    init {
        scope.launch {
            shots.collectLatest { current ->
                val history = current.history ?: return@collectLatest
                val result = runCatching {
                    sendJson(context, SyncPaths.CLUB_STATS, ClubDistances.from(history + current.live).toJson())
                }
                DebugLog.log("Phone sync") { "club distances sent to the watch ok=${result.isSuccess} (${history.size} past shots, ${current.live.size} this round)" }
            }
        }
    }

    /** Sets the shots of every round saved in the history. */
    fun setHistory(pastShots: List<Shot>) = shots.update { it.copy(history = pastShots) }

    /** Sets the shots of the round in progress, or none when there isn't one. */
    fun setLive(roundShots: List<Shot>) = shots.update { it.copy(live = roundShots) }
}
