package com.justneel.golfrangefinder.phone.data.server

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.justneel.golfrangefinder.phone.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

private val Context.serverDataStore: DataStore<Preferences> by preferencesDataStore(name = "server_settings")

class DataStoreServerSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : ServerSettingsRepository {
    private val tokenKey = stringPreferencesKey("token")

    // The token starts as the one built in from local.properties. Debug builds can replace it in Settings.
    override val settings: Flow<ServerSettings> = context.serverDataStore.data.map { prefs ->
        ServerSettings(token = prefs[tokenKey] ?: BuildConfig.SERVER_TOKEN)
    }

    override suspend fun save(settings: ServerSettings) {
        context.serverDataStore.edit {
            it[tokenKey] = settings.token.trim()
        }
    }
}
