package com.justneel.golfrangefinder.wear.debug

import androidx.compose.runtime.Composable
import kotlinx.serialization.json.JsonElement

/** The release build's version of [DebugUi]: it publishes nothing, and the values are never built. */
@Suppress("UNUSED_PARAMETER")
object DebugUi {
    inline fun provide(key: String, value: () -> JsonElement) = Unit

    fun remove(key: String) = Unit

    inline fun record(key: String, value: () -> JsonElement) = Unit

    @Composable
    inline fun Provide(key: String, value: () -> JsonElement) = Unit
}
