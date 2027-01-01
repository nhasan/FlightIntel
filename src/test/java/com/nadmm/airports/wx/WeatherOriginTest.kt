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

import com.nadmm.airports.afd.fixedAirportOrigin
import com.nadmm.airports.ui.map.MapOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherOriginTest {
    @Test
    fun airportDetailsUsesThePublishedAirportCodeAndSuppliedSearchArea() {
        val field = requireNotNull(fixedAirportOrigin("123A", " KTTN ", "TTN", 40.25, -74.81, 65.0))
        val airport = requireNotNull(field.weatherOrigin(10))
        assertEquals("KTTN", airport.id)
        assertFalse(airport.isStation)
        assertEquals(MapOrigin(40.25, -74.81, 10), airport.area)
        assertEquals(65.0, airport.altitude, 0.0)
    }

    @Test
    fun anAirportWithoutIcaoUsesTheFaaIdAndOpensTheList() {
        val field = requireNotNull(fixedAirportOrigin("234A", " ", " 39N ", 0.0, 0.0, 0.0))
        val airport = requireNotNull(field.weatherOrigin(30))
        assertFalse(airport.isStation)
        assertEquals("39N", airport.id)
    }

    @Test
    fun aSearchedStationOpensItsOwnMap() {
        val station = requireNotNull(fixedWeatherOrigin(" KFZY ", 40.0, -74.0, 50, isStation = true))
        assertTrue(station.isStation)
        assertEquals("KFZY", station.id)
        assertEquals(MapOrigin(40.0, -74.0, 50), station.area)
    }

    @Test
    fun invalidChildLaunchesCannotSelectTheDevice() {
        for (latitude in listOf(null, Double.NaN, -90.1, 90.1)) {
            assertNull(fixedWeatherOrigin("KTTN", latitude, -74.0, 30, isStation = true))
        }
        for (longitude in listOf(null, Double.POSITIVE_INFINITY, -180.1, 180.1)) {
            assertNull(fixedWeatherOrigin("KTTN", 40.0, longitude, 30, isStation = false))
        }
        assertNull(fixedWeatherOrigin("KTTN", 40.0, -74.0, 30, isStation = false, altitudeMeters = Double.NaN))
        assertNull(fixedWeatherOrigin("KTTN", 40.0, -74.0, 0, isStation = false))
        assertNull(fixedWeatherOrigin(" ", 40.0, -74.0, 30, isStation = true))
    }
}
