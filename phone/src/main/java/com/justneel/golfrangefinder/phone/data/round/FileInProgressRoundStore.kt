package com.justneel.golfrangefinder.phone.data.round

import android.content.Context
import com.justneel.golfrangefinder.phone.di.IODispatcher
import com.justneel.golfrangefinder.shared.round.RoundSnapshot
import com.justneel.golfrangefinder.shared.round.RoundSnapshotJson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

class FileInProgressRoundStore @Inject constructor(
    @ApplicationContext private val context: Context,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : InProgressRoundStore {

    private val file: File get() = File(context.filesDir, "round_in_progress.json")

    override suspend fun save(snapshot: RoundSnapshot) = withContext(ioDispatcher) {
        // Write to a temporary file first, so a crash mid-write can't leave a broken snapshot.
        val temp = File(context.filesDir, "round_in_progress.json.tmp")
        temp.writeText(RoundSnapshotJson.encode(snapshot))
        temp.renameTo(file)
        Unit
    }

    override suspend fun load(): RoundSnapshot? = withContext(ioDispatcher) {
        file.takeIf { it.exists() }?.let { runCatching { RoundSnapshotJson.decode(it.readText()) }.getOrNull() }
    }

    override suspend fun clear() {
        withContext(ioDispatcher) { file.delete() }
    }
}
