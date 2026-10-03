package com.justneel.golfrangefinder.phone.sync

import android.content.Context
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import kotlinx.coroutines.tasks.await

/**
 * Sends [json] to the paired watch. The JSON travels as an asset, because data items are limited to
 * 100 KB and a whole course can be larger.
 */
internal suspend fun sendJson(context: Context, path: String, json: String) {
    val request = PutDataMapRequest.create(path).apply {
        dataMap.putAsset(SyncPaths.PAYLOAD_KEY, Asset.createFromBytes(json.toByteArray()))
        // A timestamp makes sending the same content again count as a change.
        dataMap.putLong("sentAt", System.currentTimeMillis())
    }.asPutDataRequest().setUrgent()
    Wearable.getDataClient(context).putDataItem(request).await()
}

/** Reads the JSON payload from a data item the watch sent. */
internal suspend fun readJson(context: Context, item: DataItem): String? {
    val asset = DataMapItem.fromDataItem(item).dataMap.getAsset(SyncPaths.PAYLOAD_KEY) ?: return null
    val response = Wearable.getDataClient(context).getFdForAsset(asset).await()
    return response.inputStream.bufferedReader().use { it.readText() }
}

/** Sends a course's imagery: the JPEG and its bounds, as two assets of one data item. */
internal suspend fun sendImageryItem(context: Context, path: String, jpeg: ByteArray, boundsJson: String) {
    val request = PutDataMapRequest.create(path).apply {
        dataMap.putAsset(SyncPaths.IMAGE_KEY, Asset.createFromBytes(jpeg))
        dataMap.putAsset(SyncPaths.IMAGE_BOUNDS_KEY, Asset.createFromBytes(boundsJson.toByteArray()))
        dataMap.putLong("sentAt", System.currentTimeMillis())
    }.asPutDataRequest().setUrgent()
    Wearable.getDataClient(context).putDataItem(request).await()
}
