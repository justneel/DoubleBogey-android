package com.maphack.doublebogey.phone

import android.app.Application
import com.maphack.doublebogey.phone.data.flags.FlagSync
import com.maphack.doublebogey.phone.debug.DebugLog
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class DoubleBogeyApplication : Application() {
    @Inject lateinit var flagSync: FlagSync

    override fun onCreate() {
        super.onCreate()
        DebugLog.init(this)
        flagSync.start()
    }
}
