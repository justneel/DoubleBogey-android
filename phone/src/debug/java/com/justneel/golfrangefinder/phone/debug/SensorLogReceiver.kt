package com.justneel.golfrangefinder.phone.debug

import android.content.Context
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.justneel.golfrangefinder.phone.sync.SensorLogStore
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Takes the watch's sensor log, a finished segment at a time, into the phone's own log (`files/sensor-log.jsonl`), and tells the
 * watch when a segment is safely on disk so it can delete its copy. Debug builds only. See [SensorLogStore].
 */
object SensorLogReceiver {
    // Not tied to the listener service, which can stop as soon as it has handed over the channel.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun onChannelOpened(context: Context, channel: ChannelClient.Channel) {
        val (name, bytes) = SyncPaths.decodeSensorLogChannel(channel.path) ?: return
        val app = context.applicationContext
        scope.launch {
            val client = Wearable.getChannelClient(app)
            val saved = runCatching {
                val input = client.getInputStream(channel).await()
                SensorLogStore(app.filesDir).save(name, bytes, input)
            }.getOrElse {
                DebugLog.log("Sensor log") { "couldn't take $name from the watch: ${it.message}" }
                false
            }
            runCatching { client.close(channel).await() }
            if (!saved) {
                DebugLog.log("Sensor log") { "$name from the watch was incomplete: not kept, the watch will send it again" }
                return@launch
            }
            DebugLog.log("Sensor log") { "kept $name from the watch ($bytes bytes)" }
            runCatching { Wearable.getMessageClient(app).sendMessage(channel.nodeId, SyncPaths.DEBUG_SENSOR_LOG_SAVED, name.toByteArray()).await() }
                .onFailure { DebugLog.log("Sensor log") { "couldn't tell the watch it has $name: ${it.message}" } }
        }
    }
}
