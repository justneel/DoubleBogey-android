package com.maphack.doublebogey.wear.data.round

import com.maphack.doublebogey.shared.round.RoundSnapshot
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The round in progress, kept in memory only, so it lasts as long as the app does. A watch app that has been closed gets the round back
 * from the phone's copy on the Data Layer, which already holds the shots the watch sent.
 */
@Singleton
class InMemoryInProgressRoundStore @Inject constructor() : InProgressRoundStore {
    @Volatile
    private var snapshot: RoundSnapshot? = null

    override suspend fun save(snapshot: RoundSnapshot) {
        this.snapshot = snapshot
    }

    override suspend fun load(): RoundSnapshot? = snapshot

    override suspend fun clear() {
        snapshot = null
    }
}
