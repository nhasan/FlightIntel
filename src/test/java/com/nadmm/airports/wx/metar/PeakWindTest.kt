package com.nadmm.airports.wx.metar

import org.junit.Assert.assertEquals
import org.junit.Test

class PeakWindTest {
    private fun parse(group: String) = Metar().also { MetarParser.parsePeakWind(group, it) }

    @Test
    fun hoursAndMinutes() {
        // KSTL 061651Z ... RMK AO2 PK WND 25026/1620
        val metar = parse("25026/1620")
        assertEquals(250, metar.windPeakDirDegrees)
        assertEquals(26, metar.windPeakKnots)
        assertEquals(16, metar.windPeakHour)
        assertEquals(20, metar.windPeakMinute)
    }

    @Test
    fun minutesPastTheHour() {
        val metar = parse("28045/15")
        assertEquals(280, metar.windPeakDirDegrees)
        assertEquals(45, metar.windPeakKnots)
        assertEquals(-1, metar.windPeakHour)
        assertEquals(15, metar.windPeakMinute)
    }

    @Test
    fun threeDigitSpeed() {
        val metar = parse("320105/0542")
        assertEquals(320, metar.windPeakDirDegrees)
        assertEquals(105, metar.windPeakKnots)
        assertEquals(5, metar.windPeakHour)
        assertEquals(42, metar.windPeakMinute)
    }

    @Test
    fun unreadableGroupsAreLeftOut() {
        for (group in listOf("25026", "2502/1620", "25026/162", "SLP993", "")) {
            val metar = parse(group)
            assertEquals(group, Int.MAX_VALUE, metar.windPeakKnots)
            assertEquals(group, Int.MAX_VALUE, metar.windPeakDirDegrees)
        }
    }
}
