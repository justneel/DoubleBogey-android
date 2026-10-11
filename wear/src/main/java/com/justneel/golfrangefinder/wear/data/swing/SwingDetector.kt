package com.justneel.golfrangefinder.wear.data.swing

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
 * A swing shows up as a short burst of fast wrist rotation. The detector starts tracking a burst when
 * rotation passes [startThresholdDegPerSec], and reports a swing if the burst peaks above
 * [peakThresholdDegPerSec] and lasts between [minDurationMs] and [maxDurationMs]. After a swing it ignores
 * input for [refractoryMs], so one swing isn't reported twice.
 *
 * A hand shake turns back and forth, so a burst that reverses more than [maxReversals] times is ignored. The swing
 * also has to be fast enough ([peakThresholdDegPerSec]) and long enough ([minDurationMs]). The thresholds are low because the watch also checks that the player stood still before the swing (`PositionHistory.wasStationary`), which keeps out walking and gestures. The defaults are a starting point. Debug builds log every burst (peak and
 * duration), so they can be tuned from a real round.
 */
class SwingDetector(
    private val startThresholdDegPerSec: Double = 180.0,
    private val endThresholdDegPerSec: Double = 90.0,
    private val peakThresholdDegPerSec: Double = 200.0,
    private val minDurationMs: Long = 350,
    private val maxDurationMs: Long = 1500,
    private val refractoryMs: Long = 2500,
    private val endQuietMs: Long = 350,
    /** A swing turns one way, then snaps through. A burst that turns back this many times is a shake. */
    private val maxReversals: Int = 2,
    /** Called with every burst the detector finishes, accepted or not, so thresholds can be tuned from a log. */
    private val onBurst: (peakDegPerSec: Double, durationMs: Long, reversals: Int, accepted: Boolean) -> Unit = { _, _, _, _ -> },
) {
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
        val accepted = peak >= peakThresholdDegPerSec && duration in minDurationMs..maxDurationMs && reversals <= maxReversals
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

    private companion object {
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
