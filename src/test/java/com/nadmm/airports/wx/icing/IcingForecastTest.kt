/*
 * FlightIntel for Pilots
 *
 * Copyright 2026 Nadeem Hasan <nhasan@nadmm.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.nadmm.airports.wx.icing

import com.nadmm.airports.wx.sigmet.SigmetCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class IcingForecastTest {
    @Test fun opensOnMaximumAnalysisWithTheExistingGifAndCache() {
        val chart = IcingForecast()
        assertEquals(0, chart.hour)
        assertEquals(IcingAltitude.MAX, chart.altitude)
        assertEquals("Icing severity, Max in Column, Analysis", chart.description)
        assertEquals("/data/products/icing/F00_cip_max_sev.gif", chart.path)
        assertEquals("wx/icing", chart.product.cacheDirectory)
        assertTrue(chart.product.accepts("image/gif", 1000, 720))
        assertFalse(chart.product.accepts("image/png", 1000, 720))
        assertNotEquals(SigmetCategory.ICING.product, chart.product)
    }

    @Test fun eachPeriodAndAltitudeSelectsItsOwnSeverityChart() {
        val periods = listOf(
            0 to "F00_cip", 1 to "F01_fip", 2 to "F02_fip", 3 to "F03_fip", 6 to "F06_fip",
            9 to "F09_fip", 12 to "F12_fip", 15 to "F15_fip", 18 to "F18_fip",
        )
        val levels = listOf("max", "010", "030", "060", "090", "120", "150", "180", "210", "240", "270")
        assertEquals(periods.map { it.first }, IcingForecast.hours)
        assertEquals("Analysis", IcingForecast.periodLabel(0))
        assertEquals("1 hour forecast", IcingForecast.periodLabel(1))
        assertEquals("18 hour forecast", IcingForecast.periodLabel(18))
        assertEquals(levels, IcingAltitude.entries.map { it.code })
        val keys = mutableSetOf<String>()
        for ([hour, prefix] in periods) {
            for (level in IcingAltitude.entries) {
                val chart = IcingForecast(hour, level)
                assertEquals("${prefix}_${level.code}_sev.gif", chart.fileName)
                assertEquals(chart.fileName, chart.cacheName)
                assertTrue(keys.add(chart.cacheName))
                assertEquals(IcingForecast().zoomKey, chart.zoomKey)
            }
        }
        assertEquals(99, keys.size)
        for (hour in listOf(-1, 4, 5, 7, 21)) {
            assertThrows(IllegalArgumentException::class.java) { IcingForecast(hour) }
        }
    }

    @Test fun arrowsTraverseThePickerInOrderWithoutChangingTheForecastHour() {
        val first = IcingForecast(hour = 6)
        assertNull(first.step(-1))
        val charts = generateSequence(first) { it.step(1) }.toList()
        assertEquals(IcingAltitude.entries.map { first.copy(altitude = it) }, charts)
        assertEquals(
            listOf(
                "Max in Column", "1,000 ft MSL", "3,000 ft MSL", "6,000 ft MSL", "9,000 ft MSL",
                "12,000 ft MSL", "15,000 ft MSL", "FL180", "FL210", "FL240", "FL270",
            ), charts.map { it.altitude.label },
        )
        assertNull(charts.last().step(1))
        assertEquals(charts.reversed(), generateSequence(charts.last()) { it.step(-1) }.toList())
    }

    @Test fun changingPeriodKeepsTheSelectedAltitude() {
        val analysis = IcingForecast(altitude = IcingAltitude.MSL_6000)
        assertEquals("F00_cip_060_sev.gif", analysis.fileName)
        val forecast = analysis.copy(hour = 6)
        assertEquals("F06_fip_060_sev.gif", forecast.fileName)
        assertEquals("Icing severity, 6,000 ft MSL, 6 hour forecast", forecast.description)
        assertEquals("F06_fip_090_sev.gif", forecast.step(1)?.fileName)
    }
}
