package com.maphack.doublebogey.phone

import android.app.Application
import com.maphack.doublebogey.phone.debug.DebugLog
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class DoubleBogeyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DebugLog.init(this)
    }
}
