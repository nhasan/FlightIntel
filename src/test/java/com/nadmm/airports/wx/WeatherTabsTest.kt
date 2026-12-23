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

package com.nadmm.airports.wx

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTabsTest {
    @Test fun reportsAndChartsKeepTheirSwipeOrder() {
        assertEquals(
            listOf("METAR", "TAF", "PIREP", "Winds Aloft", "GFA", "SIGMETs", "Prog Charts", "Icing"),
            WeatherTab.entries.map { it.label },
        )
        assertEquals(WeatherTab.METAR, WeatherTab.entries.first())
    }

    @Test fun reportsFromTheSameStationReuseTheObservationUntilItExpires() {
        val fetched = 1_780_000_000_000L
        val initial = StationDetailState()
        assertTrue(initial.needsObservation(fetched))
        assertFalse(initial.copy(refreshing = true).needsObservation(fetched))
        val report = StationReport(Metar(stationId = "KDEN", fetchTime = fetched), ReportStatus.AVAILABLE)
        val ready = initial.copy(report = report)
        assertFalse(ready.needsObservation(fetched + MetarRepository.maxAge - 1))
        assertTrue(ready.needsObservation(fetched + MetarRepository.maxAge))
        assertTrue(initial.copy(report = StationReport(null, ReportStatus.FAILED)).needsObservation(fetched))
    }

    @Test fun alternateTafShowsMagneticDirectionFromTheMetarStation() {
        assertEquals("8.5 NM NW of KSQL", tafPosition("KSQL", 8.51f, -41f, -13f))
        assertEquals("5 NM WNW of KABC", tafPosition("KABC", 5f, -46f, -13f))
        assertEquals("12 NM N of KABC", tafPosition("KABC", 12f, 348f, 14f))
        assertEquals("0 NM from KABC", tafPosition("KABC", 0f, 0f, 14f))
    }

    @Test fun forecastStripKeepsHorizontalMotionAtBothEdgesAndPassesVerticalMotion() = runBlocking {
        var scrollable = true
        val strip = ChartPeriodScroll { scrollable }
        fun drag(x: Float) = strip.onPostScroll(Offset.Zero, Offset(x, 20f), NestedScrollSource.UserInput)
        suspend fun fling(x: Float) = strip.onPostFling(Velocity.Zero, Velocity(x, 100f))
        for (x in listOf(-50f, 0f, 50f)) {
            assertEquals(Offset(x, 0f), drag(x))
            assertEquals(Velocity(x, 0f), fling(x))
        }
        // Once all hours fit, the same swipe should reach the pager.
        scrollable = false
        assertEquals(Offset.Zero, drag(-50f))
        assertEquals(Velocity.Zero, fling(50f))
    }
}
