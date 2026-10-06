package com.justneel.golfrangefinder.phone

import android.app.Application
import com.justneel.golfrangefinder.phone.debug.DebugLog
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class GolfRangefinderApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DebugLog.init(this)
    }
}
