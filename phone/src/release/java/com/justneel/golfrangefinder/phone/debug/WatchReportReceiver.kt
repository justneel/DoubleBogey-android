package com.justneel.golfrangefinder.phone.debug

import android.content.Context
import com.google.android.gms.wearable.ChannelClient

/** The release build's version: the watch sends no reports, and the phone keeps none. */
@Suppress("UNUSED_PARAMETER")
object WatchReportReceiver {
    fun onChannelOpened(context: Context, channel: ChannelClient.Channel) = Unit
}
