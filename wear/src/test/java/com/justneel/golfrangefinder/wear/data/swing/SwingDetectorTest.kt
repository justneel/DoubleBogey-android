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
        val events = run(burst(startMs = 1_000, peak = 1_900.0, durationMs = 500))
        assertThat(events).hasSize(1)
        assertThat(events.single().peakDegPerSec).isAtLeast(1_890.0)
    }

    @Test
    fun reportsTheTimeOfThePeak() {
        val event = run(burst(startMs = 1_000, peak = 1_900.0, durationMs = 500)).single()
        // A half-sine peaks in the middle of the burst.
        assertThat(event.timestampMs.toDouble()).isWithin(30.0).of(1_250.0)
    }

    @Test
    fun ignoresPracticeSwingsGesturesAndWalking() {
        // On the course, none of the false detections reached 1,000 deg/s, and the shots all passed 1,400.
        assertThat(run(burst(startMs = 0, peak = 150.0, durationMs = 600))).isEmpty()
        assertThat(run(burst(startMs = 0, peak = 450.0, durationMs = 900))).isEmpty()
        assertThat(run(burst(startMs = 0, peak = 900.0, durationMs = 700))).isEmpty()
        assertThat(run(burst(startMs = 0, peak = 1_300.0, durationMs = 600))).isEmpty()
    }

    @Test
    fun acceptsASwingThatTurnsBackAndForth() {
        // Real swings were thrown out for changing direction. Now only the speed counts.
        val swing = burst(startMs = 0, peak = 1_800.0, durationMs = 500).mapIndexed { i, it ->
            val sign = if (i % 20 < 10) 1.0 else -1.0
            it.copy(axesDegPerSec = doubleArrayOf(sign * it.rotationDegPerSec, 0.0, 0.0))
        }
        assertThat(run(swing)).hasSize(1)
    }

    @Test
    fun ignoresABriefJolt() {
        // A bump of the wrist is fast but very short.
        assertThat(run(burst(startMs = 0, peak = 2_000.0, durationMs = 60))).isEmpty()
    }

    @Test
    fun ignoresAMotionThatLastsTooLong() {
        assertThat(run(burst(startMs = 0, peak = 1_800.0, durationMs = 2_500))).isEmpty()
    }

    @Test
    fun reportsOnlyOneSwingForARapidFollowUp() {
        val events = run(burst(1_000, 1_800.0, 500, quietAfterMs = 300) + burst(2_000, 1_800.0, 500))
        assertThat(events).hasSize(1)
    }

    @Test
    fun reportsTwoSwingsFarApart() {
        val events = run(burst(1_000, 1_800.0, 500) + burst(8_000, 2_000.0, 500))
        assertThat(events).hasSize(2)
    }
}
