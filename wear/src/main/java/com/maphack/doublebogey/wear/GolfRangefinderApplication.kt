package com.maphack.doublebogey.wear

import android.app.Application
import com.maphack.doublebogey.wear.data.LegacyStorage
import com.maphack.doublebogey.wear.debug.DebugLog
import com.maphack.doublebogey.wear.debug.SensorLog
import com.maphack.doublebogey.wear.debug.WatchLogStream
import com.maphack.doublebogey.wear.debug.SwingRecorder
import com.maphack.doublebogey.wear.debug.WatchReportCollector
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class DoubleBogeyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        LegacyStorage.clear(this)
        DebugLog.init(this)
        SwingRecorder.init(this)
        WatchLogStream.init(this)
        SensorLog.init(this)
        WatchReportCollector.init(this)
    }
}
