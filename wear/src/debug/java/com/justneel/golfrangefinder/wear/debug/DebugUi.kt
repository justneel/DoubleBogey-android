package com.justneel.golfrangefinder.wear.debug

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

/**
 * Debug builds only: the state that screens and view models keep to themselves (the page showing, the map's zoom, the step of
 * confirming a shot, the compass, the recent GPS fixes), published by name so **Screenshot the watch** can save it with the
 * round (see [WatchReportCollector]). A provider is read only when a report is taken. Release builds have an empty version of
 * this object, so nothing is kept and no JSON is built.
 */
object DebugUi {
    private const val MAX_RECORDS = 60

    private val providers = ConcurrentHashMap<String, () -> JsonElement>()
    private val records = ConcurrentHashMap<String, ArrayDeque<JsonElement>>()

    /** Publishes the state under [key], read when a report is taken. A later call with the same key replaces it. */
    fun provide(key: String, value: () -> JsonElement) {
        providers[key] = value
    }

    fun remove(key: String) {
        providers.remove(key)
    }

    /** Keeps the last [MAX_RECORDS] values built for [key], oldest first: a short history, such as the last GPS fixes. */
    fun record(key: String, value: () -> JsonElement) {
        val queue = records.getOrPut(key) { ArrayDeque() }
        val element = value()
        synchronized(queue) {
            queue.addLast(element)
            while (queue.size > MAX_RECORDS) queue.removeFirst()
        }
    }

    /** Publishes [value] for as long as the calling composable is on screen. */
    @Composable
    fun Provide(key: String, value: () -> JsonElement) {
        val latest by rememberUpdatedState(value)
        DisposableEffect(key) {
            provide(key) { latest() }
            onDispose { remove(key) }
        }
    }

    /** Everything published, by name. Call it on the main thread, because providers read Compose state. */
    fun snapshot(): JsonObject {
        val out = linkedMapOf<String, JsonElement>()
        providers.toSortedMap().forEach { (key, provider) ->
            out[key] = runCatching(provider).getOrElse { JsonPrimitive("couldn't read: ${it.message}") }
        }
        records.toSortedMap().forEach { (key, queue) ->
            out[key] = JsonArray(synchronized(queue) { queue.toList() })
        }
        return JsonObject(out)
    }
}
