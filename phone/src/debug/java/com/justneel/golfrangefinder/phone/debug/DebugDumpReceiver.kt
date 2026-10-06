package com.justneel.golfrangefinder.phone.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.wearable.Wearable
import com.justneel.golfrangefinder.datalayer.items
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.data.round.InProgressRoundStore
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.phone.round.session.RoundSession
import com.justneel.golfrangefinder.shared.round.summary
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Writes what the phone knows to the debug log when it gets the broadcast `com.justneel.golfrangefinder.DEBUG_DUMP`:
 *
 *     adb shell am broadcast -n com.justneel.golfrangefinder/.phone.debug.DebugDumpReceiver -a com.justneel.golfrangefinder.DEBUG_DUMP
 *
 * Then read it with `adb logcat -d -s GolfDebug`. Debug builds only.
 */
class DebugDumpReceiver : BroadcastReceiver() {
    /** What the dump reads. A receiver can't be injected here, so it asks Hilt for these when the broadcast arrives. */
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Parts {
        fun session(): RoundSession
        fun rounds(): RoundRepository
        fun inProgress(): InProgressRoundStore
        fun courses(): CourseRepository
    }

    override fun onReceive(context: Context, intent: Intent) {
        val parts = EntryPointAccessors.fromApplication(context.applicationContext, Parts::class.java)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                dump(context, parts)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun dump(context: Context, parts: Parts) {
        val session = parts.session()
        val rounds = parts.rounds()
        val inProgress = parts.inProgress()
        val courses = parts.courses()
        val state = session.state.value
        DebugLog.log("Dump") { "---- phone state ----" }
        DebugLog.log("Dump") { "round in memory: " + (state.round?.summary() ?: "none") }
        DebugLog.log("Dump") { "tracking: " + state.tracking.let { "position=${it.position} pending=${it.pendingSwings.size} onGreen=${it.onGreen} ballAt=${it.ballAt != null}" } }
        DebugLog.log("Dump") { "session flags: watchSyncFailed=${state.watchSyncFailed} finishedRoundId=${state.finishedRoundId} roundDiscarded=${state.roundDiscarded}" }
        DebugLog.log("Dump") { "round saved for resuming: " + (inProgress.load()?.summary() ?: "none") }
        DebugLog.log("Dump") { "round history: " + rounds.all().map { "${it.id.take(8)}(${it.holes.size} holes)" } }
        DebugLog.log("Dump") { "courses on the phone: " + courses.savedCourses().map { "${it.osmId} ${it.name}" } }
        describeDataLayer(context).forEach { line -> DebugLog.log("Dump") { line } }
        DebugLog.log("Dump") { "---- end ----" }
    }
}

/** What the Data Layer holds: the nodes this device sees, and the items under each path that the apps use. */
private suspend fun describeDataLayer(context: Context): List<String> {
    val out = mutableListOf<String>()
    val nodes = runCatching { Wearable.getNodeClient(context).connectedNodes.await() }
    out += "connected nodes: " + nodes.fold({ list -> list.map { "${it.displayName}(${it.id.take(6)}, nearby=${it.isNearby})" }.toString() }, { "couldn't read: $it" })
    val local = runCatching { Wearable.getNodeClient(context).localNode.await() }
    out += "this node: " + local.fold({ "${it.displayName}(${it.id.take(6)})" }, { "couldn't read: $it" })
    listOf(SyncPaths.COURSES_PREFIX, SyncPaths.IMAGERY_PREFIX, SyncPaths.BAG, SyncPaths.SETTINGS, SyncPaths.ROUND_COPIES_PREFIX).forEach { prefix ->
        val found = runCatching { items(context, prefix) }
        out += "items $prefix: " + found.fold({ list -> "${list.size} " + list.map { "${it.uri.path}@${it.uri.host?.take(6)}" } }, { "couldn't read: $it" })
    }
    return out
}
