package com.maphack.doublebogey.wear.data.club

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.maphack.doublebogey.shared.round.ClubDistances
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

private val Context.distancesDataStore: DataStore<Preferences> by preferencesDataStore(name = "club_distances")

class DataStoreClubDistancesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : ClubDistancesRepository {
    private val key = stringPreferencesKey("distances")

    override val distances: Flow<ClubDistances> = context.distancesDataStore.data.map { prefs ->
        prefs[key]?.let { ClubDistances.fromJson(it) } ?: ClubDistances()
    }

    override suspend fun save(distances: ClubDistances) {
        context.distancesDataStore.edit { it[key] = distances.toJson() }
    }
}
