package com.maphack.doublebogey.wear.data.round

import android.content.Context
import com.maphack.doublebogey.shared.round.Round
import com.maphack.doublebogey.shared.round.RoundJson
import com.maphack.doublebogey.wear.di.IODispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** Stores the last finished round as a JSON file in the app's private storage. */
class FileRoundRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : RoundRepository {

    private val directory: File get() = File(context.filesDir, "rounds").also { it.mkdirs() }

    override suspend fun save(round: Round) = withContext(ioDispatcher) {
        val file = File(directory, "${round.id}.json")
        file.writeText(RoundJson.encode(round))
        directory.listFiles { f -> f.extension == "json" && f != file }.orEmpty().forEach { it.delete() }
    }

    override suspend fun get(id: String): Round? = withContext(ioDispatcher) {
        File(directory, "$id.json").takeIf { it.exists() }?.let { RoundJson.decode(it.readText()) }
    }

    override suspend fun trim(): Unit = withContext(ioDispatcher) {
        directory.listFiles { f -> f.extension == "json" }.orEmpty().sortedByDescending { it.lastModified() }.drop(1).forEach { it.delete() }
    }
}
