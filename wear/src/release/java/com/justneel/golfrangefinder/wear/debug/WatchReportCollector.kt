package com.justneel.golfrangefinder.wear.debug

import android.app.Application
import android.content.Context

/** The release build's version of the screenshot report: the watch never takes one. */
@Suppress("UNUSED_PARAMETER")
object WatchReportCollector {
    fun init(application: Application) = Unit

    fun onRequest(context: Context, reportId: String, phoneNodeId: String) = Unit
}
