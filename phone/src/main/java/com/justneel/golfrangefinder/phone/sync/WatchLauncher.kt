package com.justneel.golfrangefinder.phone.sync

/** Opens the app on the paired watch. */
interface WatchLauncher {
    /**
     * Opens the watch app on the round [roundId], on every connected watch. The watch has the round by then, or gets
     * it moments later, so the app is already showing the round when someone looks at it. Throws if no watch can be reached.
     */
    suspend fun openRound(roundId: String)
}
