package com.justneel.golfrangefinder.wear

import android.app.Application
import com.justneel.golfrangefinder.wear.debug.DebugLog
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class GolfRangefinderApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DebugLog.init(this)
    }
}
