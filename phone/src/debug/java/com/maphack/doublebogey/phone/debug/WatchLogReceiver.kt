package com.maphack.doublebogey.phone.debug

import android.content.Context
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.maphack.doublebogey.phone.sync.WatchLogStore
import com.maphack.doublebogey.shared.sync.SyncPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Takes the watch's debug log, a finished segment at a time, into the phone's own copy (`files/watch-debug.log`), and tells the watch
 * when a segment is safely on disk so it can delete its copy. The watch sends it all the time, with no setting. Debug builds only.
 * Read it with `adb shell run-as com.maphack.doublebogey cat files/watch-debug.log`.
 */
object WatchLogReceiver {
    // Not tied to the listener service, which can stop as soon as it has handed over the channel.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun onChannelOpened(context: Context, channel: ChannelClient.Channel) {
        val (name, bytes) = SyncPaths.decodeWatchLogChannel(channel.path) ?: return
        val app = context.applicationContext
        scope.launch {
            val client = Wearable.getChannelClient(app)
            val saved = runCatching {
                val input = client.getInputStream(channel).await()
                WatchLogStore(app.filesDir).save(name, bytes, input)
            }.getOrElse {
                DebugLog.log("Watch log") { "couldn't take $name from the watch: ${it.message}" }
                false
            }
            runCatching { client.close(channel).await() }
            if (!saved) {
                DebugLog.log("Watch log") { "$name from the watch was incomplete: not kept, the watch will send it again" }
                return@launch
            }
            runCatching { Wearable.getMessageClient(app).sendMessage(channel.nodeId, SyncPaths.DEBUG_WATCH_LOG_SAVED, name.toByteArray()).await() }
                .onFailure { DebugLog.log("Watch log") { "couldn't tell the watch it has $name: ${it.message}" } }
        }
    }
}
