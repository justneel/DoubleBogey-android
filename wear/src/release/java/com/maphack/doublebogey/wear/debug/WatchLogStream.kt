package com.maphack.doublebogey.wear.debug

import android.content.Context

/** The release build's version: the watch streams no debug log. */
@Suppress("UNUSED_PARAMETER")
object WatchLogStream {
    fun init(context: Context) = Unit
    fun add(source: String, line: String) = Unit
    fun onSavedByPhone(name: String) = Unit
}
