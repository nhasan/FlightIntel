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

package com.nadmm.airports.utils

import com.nadmm.airports.aeronav.DtppViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ChartCodeTest {
    @Test
    fun theDataCodesHaveTheirTitles() {
        // As the d-TPP data gives them
        assertEquals("Terminal Arrivals (STAR)", DataUtils.decodeChartCode("STR"))
        assertEquals("Obstacle Departures (ODP)", DataUtils.decodeChartCode("ODP"))
        assertEquals("RNAV Departure Notes (AAUP)", DataUtils.decodeChartCode("DAU"))
        // As older data may
        assertEquals("Terminal Arrivals (STAR)", DataUtils.decodeChartCode("STAR"))
        assertEquals("Obstacle Departures (ODP)", DataUtils.decodeChartCode("DPO"))
        assertEquals("Other", DataUtils.decodeChartCode("XYZ"))
    }

    @Test
    fun everyCodeInTheDataIsShownWithATitle() {
        // The chart codes in cycle 2612's d-TPP data
        val inData = listOf("IAP", "MIN", "STR", "DP", "APD", "ODP", "HOT", "LAH", "DAU")
        val shown = DtppViewModel.CHART_GROUPS.flatten()
        for (code in inData) {
            assertEquals(true, code in shown)
            assertNotEquals("Other", DataUtils.decodeChartCode(code))
        }
    }
}
