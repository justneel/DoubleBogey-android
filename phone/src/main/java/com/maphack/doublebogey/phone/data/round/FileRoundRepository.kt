package com.maphack.doublebogey.phone.data.round

import android.content.Context
import com.maphack.doublebogey.phone.di.IODispatcher
import com.maphack.doublebogey.phone.sync.ClubDistancesFeed
import com.maphack.doublebogey.shared.round.Round
import com.maphack.doublebogey.shared.round.RoundJson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** Stores each round as a JSON file in the app's private storage. */
class FileRoundRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
    private val clubDistancesFeed: ClubDistancesFeed,
) : RoundRepository {

    private val directory: File get() = File(context.filesDir, "rounds").also { it.mkdirs() }

    override suspend fun save(round: Round) = withContext(ioDispatcher) {
        File(directory, "${round.id}.json").writeText(RoundJson.encode(round))
        publishDistances()
    }

    override suspend fun get(id: String): Round? = withContext(ioDispatcher) {
        File(directory, "$id.json").takeIf { it.exists() }?.let { RoundJson.decode(it.readText()) }
    }

    override suspend fun delete(id: String): Unit = withContext(ioDispatcher) {
        File(directory, "$id.json").delete()
        publishDistances()
    }

    /** The history changed, so the watch's club distances may have too. */
    private suspend fun publishDistances() {
        runCatching { clubDistancesFeed.setHistory(all().flatMap { it.allShots }) }
    }

    override suspend fun all(): List<Round> = withContext(ioDispatcher) {
        directory.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { runCatching { RoundJson.decode(it.readText()) }.getOrNull() }
            .sortedByDescending { it.startedAtMs }
    }
}
