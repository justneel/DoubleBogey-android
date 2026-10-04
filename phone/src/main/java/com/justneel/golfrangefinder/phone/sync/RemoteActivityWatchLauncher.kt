package com.justneel.golfrangefinder.phone.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.Wearable
import com.google.common.util.concurrent.ListenableFuture
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Opens the watch app with Wear OS's remote activity helper. The helper starts an activity that handles a link, here
 * `golfrangefinder://round/<id>`, which the watch app's manifest claims.
 */
class RemoteActivityWatchLauncher @Inject constructor(
    @ApplicationContext private val context: Context,
) : WatchLauncher {
    override suspend fun openRound(roundId: String) {
        val nodes = Wearable.getNodeClient(context).connectedNodes.await()
        check(nodes.isNotEmpty()) { "No watch is connected" }
        val intent = Intent(Intent.ACTION_VIEW)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setData(Uri.parse(SyncPaths.launchLink(roundId)))
        val helper = RemoteActivityHelper(context)
        nodes.forEach { node -> helper.startRemoteActivity(intent, node.id).awaitResult() }
    }
}

private suspend fun <T> ListenableFuture<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addListener(
        {
            try {
                continuation.resume(get())
            } catch (e: Exception) {
                continuation.resumeWithException(e)
            }
        },
        { it.run() },
    )
    continuation.invokeOnCancellation { cancel(false) }
}
