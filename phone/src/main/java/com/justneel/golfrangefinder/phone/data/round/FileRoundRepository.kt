package com.justneel.golfrangefinder.phone.data.round

import android.content.Context
import com.justneel.golfrangefinder.phone.di.IODispatcher
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.RoundJson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** Stores each round as a JSON file in the app's private storage. */
class FileRoundRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : RoundRepository {

    private val directory: File get() = File(context.filesDir, "rounds").also { it.mkdirs() }

    override suspend fun save(round: Round) = withContext(ioDispatcher) {
        File(directory, "${round.id}.json").writeText(RoundJson.encode(round))
    }

    override suspend fun get(id: String): Round? = withContext(ioDispatcher) {
        File(directory, "$id.json").takeIf { it.exists() }?.let { RoundJson.decode(it.readText()) }
    }

    override suspend fun delete(id: String): Unit = withContext(ioDispatcher) {
        File(directory, "$id.json").delete()
    }

    override suspend fun all(): List<Round> = withContext(ioDispatcher) {
        directory.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { runCatching { RoundJson.decode(it.readText()) }.getOrNull() }
            .sortedByDescending { it.startedAtMs }
    }
}
