package com.maphack.doublebogey.phone.data.flags

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.maphack.doublebogey.phone.data.server.ApiProvider
import com.maphack.doublebogey.shared.flags.FlagConfig
import com.maphack.doublebogey.shared.flags.FlagRules
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject

private val Context.flagsDataStore: DataStore<Preferences> by preferencesDataStore(name = "feature_flags")

class DataStoreFlagConfigRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: ApiProvider,
) : FlagConfigRepository {
    private val installIdKey = stringPreferencesKey("install_id")
    private val rulesKey = stringPreferencesKey("rules")

    override val config: Flow<FlagConfig> = context.flagsDataStore.data
        // The first read makes the install ID. It's random, and isn't tied to a person or a device.
        .onStart { context.flagsDataStore.edit { if (it[installIdKey] == null) it[installIdKey] = UUID.randomUUID().toString() } }
        .map { prefs ->
            FlagConfig(
                installId = prefs[installIdKey].orEmpty(),
                rules = prefs[rulesKey]?.let { FlagRules.fromJson(it) } ?: FlagRules(),
            )
        }

    override suspend fun refresh() {
        val rules = api.client().flags()
        context.flagsDataStore.edit { it[rulesKey] = Json.encodeToString(FlagRules.serializer(), rules) }
    }
}
