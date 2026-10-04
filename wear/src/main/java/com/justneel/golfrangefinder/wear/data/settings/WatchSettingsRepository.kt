package com.justneel.golfrangefinder.wear.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.justneel.golfrangefinder.shared.settings.WatchSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** The phone settings the watch follows. The defaults apply until the phone sends them. */
interface WatchSettingsRepository {
    val settings: Flow<WatchSettings>
    suspend fun save(settings: WatchSettings)
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "phone_settings")

class DataStoreWatchSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : WatchSettingsRepository {
    private val rateHitsKey = booleanPreferencesKey("rate_hits")

    override val settings: Flow<WatchSettings> = context.settingsDataStore.data.map { prefs ->
        WatchSettings(rateHits = prefs[rateHitsKey] ?: true)
    }

    override suspend fun save(settings: WatchSettings) {
        context.settingsDataStore.edit { it[rateHitsKey] = settings.rateHits }
    }
}
