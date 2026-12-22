package com.maphack.doublebogey.phone.data.flags

import com.maphack.doublebogey.phone.BuildConfig
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.phone.debug.DebugLog
import com.maphack.doublebogey.phone.di.ApplicationScope
import com.maphack.doublebogey.phone.sync.WatchSync
import com.maphack.doublebogey.shared.flags.FeatureFlags
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the app's [FeatureFlags] in step with the server. It asks the server for the rules when the app starts and every half hour
 * after, tries again sooner after a failure, gives the flags the saved rules (so they work offline), and sends the rules to the
 * watch whenever they change.
 */
@Singleton
class FlagSync @Inject constructor(
    private val repository: FlagConfigRepository,
    private val flags: FeatureFlags,
    private val watch: WatchSync,
    private val appSettings: AppSettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private var started = false

    /** Starts both loops. Calling it again does nothing. */
    @Synchronized
    fun start() {
        if (started) return
        started = true
        scope.launch {
            repository.config.collect { config ->
                flags.update(config, BuildConfig.VERSION_CODE)
                DebugLog.log("Flags") { "${config.rules.flags.size} rules for install ${config.installId.take(8)}" }
                // The watch gets the rules with the settings. The phone adds them when it sends, so any settings will do.
                runCatching { watch.sendSettings(appSettings.settings.first().forWatch) }
            }
        }
        scope.launch {
            while (true) {
                val reached = runCatching { repository.refresh() }
                    .onFailure { DebugLog.log("Flags") { "Couldn't reach the server: ${it.message}" } }
                    .isSuccess
                delay(if (reached) REFRESH_MS else RETRY_MS)
            }
        }
    }

    private companion object {
        const val REFRESH_MS = 30 * 60_000L
        const val RETRY_MS = 60_000L
    }
}
