package com.justneel.golfrangefinder.wear.data.swing

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SwingDetectorTest {
    private val stepMs = 10L

    /** A half-sine burst of rotation that peaks at [peak] and lasts [durationMs], preceded and followed by stillness. */
    private fun burst(startMs: Long, peak: Double, durationMs: Long, quietAfterMs: Long = 400): List<MotionSample> {
        val samples = mutableListOf<MotionSample>()
        var t = startMs
        while (t < startMs + durationMs) {
            val phase = (t - startMs).toDouble() / durationMs
            samples += MotionSample(t, 20.0 + (peak - 20.0) * sin(PI * phase))
            t += stepMs
        }
        while (t < startMs + durationMs + quietAfterMs) {
            samples += MotionSample(t, 20.0)
            t += stepMs
        }
        return samples
    }

    private fun run(samples: List<MotionSample>): List<SwingEvent> {
        val detector = SwingDetector()
        return samples.mapNotNull { detector.onSample(it) }
    }

    @Test
    fun detectsAFullSwing() {
        val events = run(burst(startMs = 1_000, peak = 1_000.0, durationMs = 800))
        assertThat(events).hasSize(1)
        assertThat(events.single().peakDegPerSec).isAtLeast(990.0)
    }

    @Test
    fun reportsTheTimeOfThePeak() {
        val event = run(burst(startMs = 1_000, peak = 1_000.0, durationMs = 800)).single()
        // A half-sine peaks in the middle of the burst.
        assertThat(event.timestampMs.toDouble()).isWithin(30.0).of(1_400.0)
    }

    @Test
    fun ignoresWalkingAndGentleArmMotion() {
        assertThat(run(burst(startMs = 0, peak = 200.0, durationMs = 600))).isEmpty()
        assertThat(run(burst(startMs = 0, peak = 250.0, durationMs = 900))).isEmpty()
    }

    /** A burst that turns back and forth [turns] times around one axis, as a shaking hand does. */
    private fun shake(startMs: Long, peak: Double, durationMs: Long, turns: Int): List<MotionSample> {
        val samples = mutableListOf<MotionSample>()
        var t = startMs
        while (t < startMs + durationMs) {
            val phase = (t - startMs).toDouble() / durationMs
            val signed = peak * sin(PI * turns * phase)
            samples += MotionSample(t, kotlin.math.abs(signed).coerceAtLeast(300.0), doubleArrayOf(signed, 0.0, 0.0))
            t += stepMs
        }
        while (t < startMs + durationMs + 400) {
            samples += MotionSample(t, 20.0)
            t += stepMs
        }
        return samples
    }

    @Test
    fun ignoresAHandShake() {
        // A shake is fast, but it turns back and forth.
        assertThat(run(shake(startMs = 0, peak = 900.0, durationMs = 800, turns = 4))).isEmpty()
        assertThat(run(shake(startMs = 0, peak = 1_200.0, durationMs = 1_200, turns = 3))).isEmpty()
    }

    @Test
    fun acceptsASlowSwingThatTurnsOneWay() {
        // The swings recorded on the watch peaked at 350 to 450 deg/s and lasted 700 to 1300 ms.
        val swing = burst(startMs = 0, peak = 440.0, durationMs = 800).map { it.copy(axesDegPerSec = doubleArrayOf(0.0, 0.0, it.rotationDegPerSec)) }
        assertThat(run(swing)).hasSize(1)
    }

    @Test
    fun ignoresABriefJolt() {
        // A bump of the wrist is fast but very short.
        assertThat(run(burst(startMs = 0, peak = 1_200.0, durationMs = 60))).isEmpty()
    }

    @Test
    fun ignoresAMotionThatLastsTooLong() {
        assertThat(run(burst(startMs = 0, peak = 900.0, durationMs = 2_500))).isEmpty()
    }

    @Test
    fun reportsOnlyOneSwingForARapidFollowUp() {
        val events = run(burst(1_000, 1_000.0, 800, quietAfterMs = 300) + burst(2_600, 1_000.0, 800))
        assertThat(events).hasSize(1)
    }

    @Test
    fun reportsTwoSwingsFarApart() {
        val events = run(burst(1_000, 1_000.0, 800) + burst(8_000, 1_100.0, 700))
        assertThat(events).hasSize(2)
    }
}
