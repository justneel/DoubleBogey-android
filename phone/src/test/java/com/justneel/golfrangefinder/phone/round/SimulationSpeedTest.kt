package com.justneel.golfrangefinder.phone.round

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SimulationSpeedTest {
    @Test
    fun aFreshPressMovesOneMeter() {
        assertThat(SimulationSpeed.metersPerStep(0L)).isEqualTo(SimulationSpeed.START_METERS)
    }

    @Test
    fun theLongerTheArrowIsHeldTheLongerTheStep() {
        val steps = listOf(0L, 500L, 1_000L, 2_000L).map(SimulationSpeed::metersPerStep)

        assertThat(steps).isInStrictOrder()
    }

    @Test
    fun theStepStopsGrowingAtTheLimit() {
        assertThat(SimulationSpeed.metersPerStep(SimulationSpeed.RAMP_MS)).isEqualTo(SimulationSpeed.MAX_METERS)
        assertThat(SimulationSpeed.metersPerStep(60_000L)).isEqualTo(SimulationSpeed.MAX_METERS)
    }

    @Test
    fun halfwayThroughTheRampTheStepIsHalfwayToTheLimit() {
        val halfway = (SimulationSpeed.START_METERS + SimulationSpeed.MAX_METERS) / 2
        assertThat(SimulationSpeed.metersPerStep(SimulationSpeed.RAMP_MS / 2)).isWithin(0.001).of(halfway)
    }
}
