package com.maphack.doublebogey.datalayer

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.maphack.doublebogey.shared.sync.SyncPaths
import kotlinx.coroutines.tasks.await

/** What a send did. */
enum class SendResult {
    /** The item was put on the Data Layer. */
    Sent,

    /** The Data Layer already holds this exact content at the path, so nothing was sent. */
    Unchanged,
}

/**
 * Sends [json] to the paired device. The JSON travels as an asset, because data items are limited to
 * 100 KB and a whole course can be larger. Nothing is sent if the item at [path] already has this content.
 */
suspend fun sendJson(context: Context, path: String, json: String): SendResult {
    val bytes = json.toByteArray()
    return put(context, path, contentHash(bytes)) { dataMap ->
        dataMap.putAsset(SyncPaths.PAYLOAD_KEY, Asset.createFromBytes(bytes))
    }
}

/** Reads the JSON payload from a data item the paired device sent. */
suspend fun readJson(context: Context, item: DataItem): String? {
    val asset = DataMapItem.fromDataItem(item).dataMap.getAsset(SyncPaths.PAYLOAD_KEY) ?: return null
    val response = Wearable.getDataClient(context).getFdForAsset(asset).await()
    return response.inputStream.bufferedReader().use { it.readText() }
}

/**
 * Sends a course's imagery: the JPEG and its bounds, as two assets of one data item. Nothing is sent if the item
 * at [path] already has this content, so the image isn't sent again each time the phone syncs.
 */
suspend fun sendImageryItem(context: Context, path: String, jpeg: ByteArray, boundsJson: String): SendResult {
    val bounds = boundsJson.toByteArray()
    return put(context, path, contentHash(jpeg, bounds)) { dataMap ->
        dataMap.putAsset(SyncPaths.IMAGE_KEY, Asset.createFromBytes(jpeg))
        dataMap.putAsset(SyncPaths.IMAGE_BOUNDS_KEY, Asset.createFromBytes(bounds))
    }
}

/** Reads one named asset from a data item the paired device sent, such as the image or its bounds. */
suspend fun readAsset(context: Context, item: DataItem, key: String): ByteArray? {
    val asset = DataMapItem.fromDataItem(item).dataMap.getAsset(key) ?: return null
    val response = Wearable.getDataClient(context).getFdForAsset(asset).await()
    return response.inputStream.use { it.readBytes() }
}

/**
 * The items on the Data Layer whose path starts with [pathPrefix], or is exactly it when [exact], from this device and from the paired one.
 * Use it when the app starts, to pick up items that arrived while it wasn't running.
 */
suspend fun items(context: Context, pathPrefix: String, exact: Boolean = false): List<DataItem> {
    val client = Wearable.getDataClient(context)
    // An item at one path, such as /bag, wasn't found by a prefix query for that path (the watch's log shows 0 items every time while
    // the item was there), so for one the whole list is read and filtered, which is small.
    val buffer = if (exact) client.dataItems.await() else client.getDataItems(pathUri(pathPrefix), DataClient.FILTER_PREFIX).await()
    return try {
        buffer.map { it.freeze() }.filter { !exact || it.uri.path == pathPrefix }
    } finally {
        buffer.release()
    }
}

/** Deletes the items whose path starts with [pathPrefix], from the Data Layer on both devices. */
suspend fun deleteItems(context: Context, pathPrefix: String) {
    Wearable.getDataClient(context).deleteDataItems(pathUri(pathPrefix), DataClient.FILTER_PREFIX).await()
}

/** Puts an item carrying [hash], unless this device's item at [path] already has that hash. */
private suspend fun put(context: Context, path: String, hash: String, fill: (com.google.android.gms.wearable.DataMap) -> Unit): SendResult {
    if (ownItemHash(context, path) == hash) return SendResult.Unchanged
    val request = PutDataMapRequest.create(path).apply {
        fill(dataMap)
        dataMap.putString(SyncPaths.HASH_KEY, hash)
    }.asPutDataRequest().setUrgent()
    Wearable.getDataClient(context).putDataItem(request).await()
    return SendResult.Sent
}

/** The hash of the item this device put at [path], or null if there isn't one. */
private suspend fun ownItemHash(context: Context, path: String): String? {
    val node = Wearable.getNodeClient(context).localNode.await()
    val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).authority(node.id).path(path).build()
    val item = Wearable.getDataClient(context).getDataItem(uri).await() ?: return null
    return DataMapItem.fromDataItem(item).dataMap.getString(SyncPaths.HASH_KEY)
}

/** A URI that matches [path] on any device. */
private fun pathUri(path: String): Uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(path).build()

/**
 * Sends a message to every connected device. Unlike a data item, a message isn't stored: it arrives now or not at all.
 * Returns how many devices it went to.
 */
suspend fun sendMessage(context: Context, path: String, payload: ByteArray = ByteArray(0)): Int {
    val nodes = Wearable.getNodeClient(context).connectedNodes.await()
    val client = Wearable.getMessageClient(context)
    nodes.forEach { client.sendMessage(it.id, path, payload).await() }
    return nodes.size
}
