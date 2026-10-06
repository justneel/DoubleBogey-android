package com.justneel.golfrangefinder.phone.debug

import android.content.Context

/** The release build's version of the debug log: it keeps nothing, and the messages are never built. */
object DebugLog {
    fun init(context: Context) = Unit

    @Suppress("UNUSED_PARAMETER")
    inline fun log(source: String, message: () -> String) = Unit

    fun entries(): List<String> = emptyList()

    fun clear() = Unit
}
