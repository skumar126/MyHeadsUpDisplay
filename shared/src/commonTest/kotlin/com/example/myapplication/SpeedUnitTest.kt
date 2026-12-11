package com.example.myapplication

import kotlin.test.Test
import kotlin.test.assertEquals

class SpeedUnitTest {

    @Test
    fun kilometersPerHourKeepsSpeedUnchanged() {
        assertEquals(100, SpeedUnit.KILOMETERS_PER_HOUR.displaySpeed(100))
    }

    @Test
    fun milesPerHourConvertsFromKilometersPerHour() {
        assertEquals(62, SpeedUnit.MILES_PER_HOUR.displaySpeed(100))
    }

    @Test
    fun gaugeProgressUsesTheSelectedUnit() {
        assertEquals(0.5f, SpeedUnit.KILOMETERS_PER_HOUR.gaugeProgress(100), 0.001f)
        assertEquals(0.5f, SpeedUnit.MILES_PER_HOUR.gaugeProgress(100), 0.001f)
    }

    @Test
    fun gaugeProgressIsClampedToTheArc() {
        assertEquals(0f, SpeedUnit.MILES_PER_HOUR.gaugeProgress(-1), 0.001f)
        assertEquals(1f, SpeedUnit.MILES_PER_HOUR.gaugeProgress(300), 0.001f)
    }
}
