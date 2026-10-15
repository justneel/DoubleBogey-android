package com.justneel.golfrangefinder.wear.debug

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.wearable.Wearable
import com.justneel.golfrangefinder.datalayer.items
import com.justneel.golfrangefinder.shared.round.summary
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import com.justneel.golfrangefinder.wear.data.course.CourseRepository
import com.justneel.golfrangefinder.wear.data.round.InProgressRoundStore
import com.justneel.golfrangefinder.wear.data.round.RoundRepository
import com.justneel.golfrangefinder.wear.round.session.RoundSession
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Writes what the watch knows to the debug log when it gets the broadcast `com.justneel.golfrangefinder.DEBUG_DUMP`:
 *
 *     adb -s <watch> shell am broadcast -n com.justneel.golfrangefinder/.wear.debug.DebugDumpReceiver -a com.justneel.golfrangefinder.DEBUG_DUMP
 *
 * Then read it with `adb -s <watch> logcat -d -s GolfDebug`. Debug builds only.
 *
 * The action `com.justneel.golfrangefinder.DEBUG_REPORT` takes a screenshot report as **Screenshot the watch** does, but keeps it on the
 * watch, in `files/watch-reports-unsent/`, for testing without a phone.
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
        if (intent.action == ACTION_REPORT) {
            WatchReportCollector.onRequest(context, "local-${System.currentTimeMillis()}", phoneNodeId = "")
            return
        }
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

    private companion object {
        const val ACTION_REPORT = "com.justneel.golfrangefinder.DEBUG_REPORT"
    }

    private suspend fun dump(context: Context, parts: Parts) {
        val session = parts.session()
        val rounds = parts.rounds()
        val inProgress = parts.inProgress()
        val courses = parts.courses()
        val state = session.state.value
        DebugLog.log("Dump") { "---- watch state ----" }
        DebugLog.log("Dump") { "round in memory: " + (state.round?.summary() ?: "none") }
        DebugLog.log("Dump") { "tracking: position=${state.tracking.position} pending=${state.tracking.pendingSwings.size} onGreen=${state.tracking.onGreen}" }
        DebugLog.log("Dump") { "session: loading=${state.loading} error=${state.error} finishedRoundId=${state.finishedRoundId} hasGpsFix=${state.hasGpsFix} accuracy=${state.accuracyMeters}" }
        DebugLog.log("Dump") { "round saved for resuming: " + (inProgress.load()?.summary() ?: "none") }
        DebugLog.log("Dump") { "round history: " + rounds.all().map { "${it.id.take(8)}(${it.holes.size} holes)" } }
        DebugLog.log("Dump") { "courses on the watch: " + courses.courses().map { "${it.osmId} ${it.name}" } }
        DebugLog.log("Dump") {
            "permissions: location=${granted(context, Manifest.permission.ACCESS_FINE_LOCATION)} notifications=${granted(context, Manifest.permission.POST_NOTIFICATIONS)}"
        }
        describeDataLayer(context).forEach { line -> DebugLog.log("Dump") { line } }
        DebugLog.log("Dump") { "---- end ----" }
    }

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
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
