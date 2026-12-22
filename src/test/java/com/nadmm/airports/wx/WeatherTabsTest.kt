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

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherTabsTest {
    @Test fun chartTabsFollowGfaInSwipeOrder() {
        assertEquals(
            listOf("METAR", "TAF", "PIREP", "WINDS ALOFT", "GFA", "AIRMET/SIGMET", "PROG CHARTS", "ICING"),
            weatherTabs.keys.toList(),
        )
        assertEquals(GfaFragment::class.java, weatherTabs.getValue("GFA"))
        assertEquals(AirSigmetGraphicFragment::class.java, weatherTabs.getValue("AIRMET/SIGMET"))
        assertEquals(ProgChartFragment::class.java, weatherTabs.getValue("PROG CHARTS"))
        assertEquals(IcingFragment::class.java, weatherTabs.getValue("ICING"))
    }
}
