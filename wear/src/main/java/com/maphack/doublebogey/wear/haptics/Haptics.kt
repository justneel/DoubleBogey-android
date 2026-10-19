package com.maphack.doublebogey.wear.haptics

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Vibration patterns for round events. */
@Singleton
class Haptics @Inject constructor(@ApplicationContext context: Context) {
    private val vibrator: Vibrator? =
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator

    /** Whether [swingDetected] buzzes. The phone's Settings turn it off. */
    @Volatile
    var swingVibration = true

    /** Whether [saved] buzzes. Debug builds' Settings turn it off. */
    @Volatile
    var savedVibration = true

    /** Debug builds buzz for every detected swing, not only the ones that wait for a club. */
    @Volatile
    var buzzOnEveryDetection = true

    /** Two short pulses: a swing was detected and needs confirming. */
    fun swingDetected() {
        if (swingVibration) vibrate(longArrayOf(0, 40, 60, 40))
    }

    /** One firm pulse: something was saved. */
    fun saved() {
        if (savedVibration) vibrate(longArrayOf(0, 80))
    }

    private fun vibrate(pattern: LongArray) {
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
    }
}
