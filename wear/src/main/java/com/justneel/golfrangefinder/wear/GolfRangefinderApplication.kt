package com.justneel.golfrangefinder.wear

import android.app.Application
import com.justneel.golfrangefinder.wear.debug.DebugLog
import com.justneel.golfrangefinder.wear.debug.SensorLog
import com.justneel.golfrangefinder.wear.debug.SwingRecorder
import com.justneel.golfrangefinder.wear.debug.WatchReportCollector
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class GolfRangefinderApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DebugLog.init(this)
        SwingRecorder.init(this)
        SensorLog.init(this)
        WatchReportCollector.init(this)
    }
}
