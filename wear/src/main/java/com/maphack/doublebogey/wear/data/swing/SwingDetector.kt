package com.maphack.doublebogey.wear.data.swing

/** One reading from the watch's gyroscope. */
data class MotionSample(
    val timestampMs: Long,
    /** Rotation speed in degrees per second, from the gyroscope's three axes combined. */
    val rotationDegPerSec: Double,
    /** The rotation around each axis, signed. Used to tell a swing from a shake, which turns back and forth. */
    val axesDegPerSec: DoubleArray = DoubleArray(3),
)

data class SwingEvent(
    /** When rotation speed peaked. This is close to the moment of impact. */
    val timestampMs: Long,
    val peakDegPerSec: Double,
    val durationMs: Long,
)

/**
 * Finds golf swings in a stream of gyroscope samples.
 *
 * A swing is a short spike of very fast wrist rotation: the watch recorded 1,600 to 2,400 deg/s for the
 * shots players confirmed, over about half a second. Practice swings, gestures, and walking stay well under
 * 1,000 deg/s. The detector tracks a burst once rotation passes [startThresholdDegPerSec], and reports a swing if the burst
 * peaks above [peakThresholdDegPerSec] and lasts between [minDurationMs] and [maxDurationMs]. The swing is stamped at the
 * peak, which is close to impact. After a swing it ignores input for [refractoryMs], so one swing isn't reported twice.
 *
 * Direction changes are counted but don't decide anything: real swings were thrown out when they did.
 * Debug builds log every burst, and `tools/swing_replay.py` replays the recorded swing data to check the thresholds.
 */
class SwingDetector(
    private val startThresholdDegPerSec: Double = 500.0,
    private val endThresholdDegPerSec: Double = 300.0,
    minDurationMs: Long = 100,
    maxDurationMs: Long = 1500,
    refractoryMs: Long = 2500,
    endQuietMs: Long = 150,
    /** Called with every burst the detector finishes, accepted or not, so thresholds can be tuned from a log. */
    private val onBurst: (peakDegPerSec: Double, durationMs: Long, reversals: Int, accepted: Boolean) -> Unit = { _, _, _, _ -> },
) {
    /** The speed a burst has to reach to count as a swing. Debug builds change it while the round runs: see [peakThresholdFor]. */
    /** How long input is ignored after a swing. Debug builds change it while the round runs. */
    @Volatile
    var refractoryMs: Long = refractoryMs

    /** The shortest and longest a motion can be to count as a swing, and how long the wrist stays still to end it. Debug builds change them while the round runs. */
    @Volatile
    var minDurationMs: Long = minDurationMs

    @Volatile
    var maxDurationMs: Long = maxDurationMs

    @Volatile
    var endQuietMs: Long = endQuietMs

    @Volatile
    var peakThresholdDegPerSec: Double = DEFAULT_PEAK_DEG_PER_SEC

    private var burstStartMs: Long? = null
    private var peak = 0.0
    private var peakAtMs = 0L
    private var quietSinceMs: Long? = null
    private val axisEnergy = DoubleArray(3)
    private val axisReversals = IntArray(3)
    private val axisLastSign = IntArray(3)
    private var ignoreUntilMs = Long.MIN_VALUE

    /** Set after a burst runs too long, so its tail isn't mistaken for the start of a new swing. */
    private var waitingForQuiet = false

    /** Feeds one sample. Returns a [SwingEvent] when the sample completes a swing. */
    fun onSample(sample: MotionSample): SwingEvent? {
        val t = sample.timestampMs
        if (t < ignoreUntilMs) return null
        val rate = sample.rotationDegPerSec

        if (waitingForQuiet) {
            if (rate < endThresholdDegPerSec) waitingForQuiet = false
            return null
        }

        val start = burstStartMs
        if (start == null) {
            if (rate >= startThresholdDegPerSec) {
                burstStartMs = t
                trackAxes(sample.axesDegPerSec)
                peak = rate
                peakAtMs = t
                quietSinceMs = null
            }
            return null
        }

        trackAxes(sample.axesDegPerSec)
        if (rate > peak) {
            peak = rate
            peakAtMs = t
        }
        if (t - start > maxDurationMs) {
            reset()
            waitingForQuiet = true
            return null
        }
        if (rate < endThresholdDegPerSec) {
            val quietSince = quietSinceMs ?: t.also { quietSinceMs = it }
            if (t - quietSince >= endQuietMs) return finishBurst(start, quietSince)
        } else {
            quietSinceMs = null
        }
        return null
    }

    private fun finishBurst(start: Long, end: Long): SwingEvent? {
        val duration = end - start
        val axis = axisEnergy.indices.maxByOrNull { axisEnergy[it] } ?: 0
        val reversals = axisReversals[axis]
        val accepted = peak >= peakThresholdDegPerSec && duration in minDurationMs..maxDurationMs
        onBurst(peak, duration, reversals, accepted)
        val event = if (accepted) {
            ignoreUntilMs = end + refractoryMs
            SwingEvent(timestampMs = peakAtMs, peakDegPerSec = peak, durationMs = duration)
        } else {
            null
        }
        reset()
        return event
    }

    private fun trackAxes(axes: DoubleArray) {
        for (i in 0..2) {
            axisEnergy[i] += kotlin.math.abs(axes[i])
            val sign = if (axes[i] > REVERSAL_DEG_PER_SEC) 1 else if (axes[i] < -REVERSAL_DEG_PER_SEC) -1 else 0
            if (sign != 0) {
                if (axisLastSign[i] != 0 && sign != axisLastSign[i]) axisReversals[i]++
                axisLastSign[i] = sign
            }
        }
    }

    companion object {
        const val DEFAULT_PEAK_DEG_PER_SEC = 1_400.0

        /** Each step of sensitivity moves the peak threshold by this much. A higher sensitivity needs a lower peak. */
        private const val PEAK_STEP_DEG_PER_SEC = 100.0

        /** The peak threshold for a sensitivity from -5 to 5, where 0 is the normal setting. */
        fun peakThresholdFor(sensitivity: Int): Double = DEFAULT_PEAK_DEG_PER_SEC - sensitivity * PEAK_STEP_DEG_PER_SEC

        /** Turning slower than this doesn't count as a direction, so noise around zero isn't a reversal. */
        const val REVERSAL_DEG_PER_SEC = 100.0
    }

    private fun reset() {
        axisEnergy.fill(0.0)
        axisReversals.fill(0)
        axisLastSign.fill(0)
        burstStartMs = null
        quietSinceMs = null
        peak = 0.0
    }
}
