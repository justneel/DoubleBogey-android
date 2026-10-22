package com.maphack.doublebogey.wear.data

import android.content.Context
import java.io.File

/**
 * The watch keeps nothing of its own: the phone sends the course, the bag, the club distances, the settings and the round when a round
 * starts, and they live in memory. Older versions of the app saved them on the watch, so this deletes what they left behind. Run it
 * when the app starts.
 */
object LegacyStorage {
    private val files = listOf("courses", "imagery", "rounds", "round_in_progress.json", "round_in_progress.json.tmp")
    private val dataStores = listOf("club_bag", "club_distances", "phone_settings")

    fun clear(context: Context) {
        runCatching {
            files.forEach { File(context.filesDir, it).deleteRecursively() }
            dataStores.forEach { name ->
                File(context.filesDir, "datastore").listFiles { f -> f.name.startsWith(name) }.orEmpty().forEach { it.delete() }
            }
        }
    }
}
