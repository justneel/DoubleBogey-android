package com.maphack.doublebogey.wear.data.flags

import com.maphack.doublebogey.shared.flags.FeatureFlags
import com.maphack.doublebogey.wear.BuildConfig
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import com.maphack.doublebogey.wear.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gives the watch's [FeatureFlags] the rules and install ID the phone sent with the settings. The watch never asks the server.
 * Until the phone has sent them, the flags use their defaults.
 */
@Singleton
class WatchFlagSync @Inject constructor(
    private val settings: WatchSettingsRepository,
    private val flags: FeatureFlags,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private var started = false

    /** Starts following the settings. Calling it again does nothing. */
    @Synchronized
    fun start() {
        if (started) return
        started = true
        scope.launch {
            settings.settings.map { it.flags }.distinctUntilChanged().collect { flags.update(it, BuildConfig.VERSION_CODE) }
        }
    }
}
