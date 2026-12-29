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

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import com.nadmm.airports.wx.WeatherRoute.Home
import com.nadmm.airports.wx.WeatherRoute.Nearby
import com.nadmm.airports.wx.WeatherRoute.Search
import com.nadmm.airports.wx.WeatherRoute.Station
import com.nadmm.airports.wx.WeatherRoute.SwitchStation
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherNavigationTest {
    private val station = Station("KTTN")
    private val origin = fixedWeatherOrigin(40.27, -74.81, 0.0, 30, "KTTN", null, null)

    private fun restore(stack: NavBackStack<WeatherRoute>): NavBackStack<WeatherRoute> {
        val serializer = NavBackStackSerializer<WeatherRoute>()
        return Json.decodeFromString(serializer, Json.encodeToString(serializer, stack))
    }

    @Test fun ordinarySearchAndMapKeepTheirOriginAndReturnToTheSameResults() {
        val stack = NavBackStack<WeatherRoute>(Home)
        assertTrue(stack.openFrom(Home, Search))
        assertTrue(stack.openFrom(Search, Nearby(origin)))
        stack.chooseStation(Nearby(origin), station.id)
        val restored = restore(stack)
        assertEquals(listOf(Home, Search, Nearby(origin), station), restored.toList())
        assertEquals(WeatherTab.METAR, (restored.last() as Station).initialTab)
        restored.popPage()
        assertEquals(Nearby(origin), restored.last())
        restored.popPage()
        assertEquals(Search, restored.last())
        restored.popPage()
        restored.popPage()
        assertEquals(Home, restored.single())
    }

    @Test fun switchingStationOnEachReportReplacesOnlyTheDetailEntry() {
        val tabs = WeatherTab.entries.filter { it.stationReport }
        assertEquals(listOf(WeatherTab.METAR, WeatherTab.TAF, WeatherTab.PIREP, WeatherTab.WINDS_ALOFT), tabs)
        for (tab in tabs) {
            val stack = NavBackStack<WeatherRoute>(Home, Search, station)
            val picker = SwitchStation(station.id, tab)
            assertTrue(stack.openFrom(station, picker))
            val restored = restore(stack)
            restored.chooseStation(picker, "KPHL")
            val next = Station("KPHL", tab)
            assertEquals(listOf(Home, Search, next), restored.toList())
            restored.chooseStation(picker, "KDEN")
            assertEquals(next, restored.last())
            assertTrue(restored.openFrom(next, SwitchStation(next.id, tab)))
            restored.chooseStation(restored.last(), "KSFO")
            assertEquals(listOf(Home, Search, Station("KSFO", tab)), restore(restored).toList())
            restored.popPage()
            assertEquals(Search, restored.last())
        }
    }

    @Test fun sameStationAndCancelledSwitchKeepTheExistingPagerEntry() {
        val stack = NavBackStack<WeatherRoute>(Home, station)
        val picker = SwitchStation(station.id, WeatherTab.WINDS_ALOFT)
        stack.openFrom(station, picker)
        stack.chooseStation(picker, station.id)
        assertSame(station, stack.last())
        stack.openFrom(station, picker)
        stack.popPage()
        stack.chooseStation(picker, "KSFO")
        assertSame(station, stack.last())
    }

    @Test fun anAirportCanOpenADetailOrItsOwnNearbyListWithoutADeviceDestination() {
        val direct = NavBackStack<WeatherRoute>(station)
        val picker = SwitchStation("KTTN", WeatherTab.TAF)
        direct.openFrom(station, picker)
        direct.chooseStation(picker, "KPHL")
        direct.popPage()
        assertEquals(Station("KPHL", WeatherTab.TAF), restore(direct).single())

        val airport = Nearby(fixedWeatherOrigin(37.6, -122.38, 4.0, 50, null, "KSFO", "SFO"))
        val nearby = NavBackStack<WeatherRoute>(airport)
        nearby.chooseStation(airport, "KSFO")
        val restored = restore(nearby)
        restored.popPage()
        assertEquals(airport, restored.single())
        assertFalse(requireNotNull(airport.origin).isStation)
        assertFalse(restored.openFrom(airport, Search))
        assertEquals(Nearby(null), restore(NavBackStack<WeatherRoute>(Nearby(null))).single())
    }

    @Test fun anInvalidLaunchCannotNavigateToAStationOrRequestLocation() {
        val missingOrigin = Nearby(null)
        val nearby = NavBackStack<WeatherRoute>(missingOrigin)
        nearby.chooseStation(missingOrigin, "KTTN")
        assertFalse(nearby.openFrom(missingOrigin, Home))
        assertEquals(missingOrigin, nearby.single())

        val missingId = Station("")
        val direct = NavBackStack<WeatherRoute>(missingId)
        assertFalse(direct.openFrom(missingId, SwitchStation("", WeatherTab.TAF)))
        assertEquals(missingId, direct.single())
    }

    @Test fun rejectDuplicateTapsHiddenCallbacksAndSwitchingFromCharts() {
        val stack = NavBackStack<WeatherRoute>(Home)
        stack.chooseStation(Home, "  ")
        stack.chooseStation(Home, "KTTN")
        stack.chooseStation(Home, "KSFO")
        assertFalse(stack.openFrom(Home, Search))
        assertFalse(stack.openFrom(station, Search))
        assertFalse(stack.openFrom(station, SwitchStation("KSFO", WeatherTab.TAF)))
        for (tab in WeatherTab.entries.filterNot { it.stationReport }) {
            assertFalse(stack.openFrom(station, SwitchStation(station.id, tab)))
        }
        val picker = SwitchStation(station.id, WeatherTab.PIREP)
        assertTrue(stack.openFrom(station, picker))
        assertFalse(stack.openFrom(station, picker))
        assertFalse(stack.openFrom(picker, Nearby(origin)))
        stack.chooseStation(picker, "")
        assertEquals(listOf(Home, station, picker), stack.toList())
    }
}
