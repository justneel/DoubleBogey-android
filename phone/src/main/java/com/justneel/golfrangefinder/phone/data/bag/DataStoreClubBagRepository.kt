package com.justneel.golfrangefinder.phone.data.bag

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.justneel.golfrangefinder.shared.club.ClubBag
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject

private val Context.bagDataStore: DataStore<Preferences> by preferencesDataStore(name = "club_bag")

class DataStoreClubBagRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : ClubBagRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("bag")

    override val bag: Flow<ClubBag> = context.bagDataStore.data.map { prefs ->
        prefs[key]?.let { runCatching { json.decodeFromString(ClubBag.serializer(), it) }.getOrNull() } ?: ClubBag.Default
    }

    override suspend fun save(bag: ClubBag) {
        context.bagDataStore.edit { it[key] = json.encodeToString(ClubBag.serializer(), bag) }
    }
}
