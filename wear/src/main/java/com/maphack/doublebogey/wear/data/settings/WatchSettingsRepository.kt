package com.maphack.doublebogey.wear.data.settings

import com.maphack.doublebogey.shared.settings.WatchSettings
import com.maphack.doublebogey.wear.BuildConfig
import com.maphack.doublebogey.wear.debug.SensorLog
import com.maphack.doublebogey.wear.debug.SwingRecorder
import com.maphack.doublebogey.wear.haptics.Haptics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject
import javax.inject.Singleton

/** The phone settings the watch follows. The defaults apply until the phone sends them. */
interface WatchSettingsRepository {
    val settings: Flow<WatchSettings>
    suspend fun save(settings: WatchSettings)
}

/**
 * The phone's settings, kept in memory only. The defaults apply until the phone sends them, which it does when a round starts or
 * resumes and whenever a setting changes. A watch app that has just started takes them from the Data Layer.
 */
@Singleton
class InMemoryWatchSettingsRepository @Inject constructor(
    private val haptics: Haptics,
) : WatchSettingsRepository {
    // A debug build simulates until the phone says otherwise. A release build never does.
    private val state = MutableStateFlow(WatchSettings(simulateLocation = BuildConfig.SIMULATE_SENSORS))

    override val settings: Flow<WatchSettings> = state.asStateFlow().onEach { applyHaptics(it) }

    private fun applyHaptics(settings: WatchSettings) {
        haptics.swingVibration = settings.swingVibration
        haptics.savedVibration = settings.tuning.buzzWhenSaved
        haptics.buzzOnEveryDetection = settings.tuning.buzzOnEveryDetection
    }

    override suspend fun save(settings: WatchSettings) {
        SwingRecorder.enabled = settings.recordSwingData
        SensorLog.enabled = settings.recordAllSensors
        applyHaptics(settings)
        state.value = settings
    }
}
