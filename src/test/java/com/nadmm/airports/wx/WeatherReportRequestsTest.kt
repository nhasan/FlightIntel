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

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherReportRequestsTest {
    private val station = WeatherStation(
        id = "KSJC", name = "San Jose", location = "San Jose, CA", sensor = "ASOS", elevationFeet = 43,
        frequency = "", phone = "", declination = 0f, distance = 8.5f, bearing = 103f,
    )
    private val nearby = StationQuery(listOf(station))
    private val wider = StationQuery(listOf(station, station.copy(id = "KSFO")))

    @Test
    fun aCatalogChangeKeepsOnlyPlotsStillOnTheMap() {
        val updated = station.copy(name = "New name", latitude = 37.36, longitude = -121.93)
        val changed = StationQuery(listOf(updated))
        assertTrue(changed.retainsPlot(station.id))
        assertFalse(changed.retainsPlot("KSFO"))
        assertFalse(nearby.retainsPlot(station.id)) // missing coordinates
        assertFalse(StationQuery(listOf(updated.copy(latitude = 90.0))).retainsPlot(station.id))
        assertFalse(StationQuery(emptyList()).retainsPlot(station.id))
        assertTrue(StationQuery(pending = true).retainsPlot(station.id))
        assertTrue(StationQuery(retry = true).retainsPlot(station.id))
    }

    @Test
    fun resumingDuringARadiusChangeSkipsTheStillVisibleOldRows() = runBlocking {
        val requests = flowOf(nearby.copy(pending = true), wider).reportRequests().toList()
        assertEquals(listOf(setOf("KSJC", "KSFO")), requests)
    }

    @Test
    fun repeatedQueriesForTheSameStationsDoNotRestartTheCheck() = runBlocking {
        val moved = StationQuery(listOf(station.copy(distance = 7f)))
        val requests = flowOf(nearby, nearby.copy(pending = true), moved).reportRequests().toList()
        assertEquals(listOf(setOf("KSJC")), requests)
    }

    @Test
    fun changingTheDistanceOrderAloneDoesNotFetchTheSameReportsAgain() = runBlocking {
        val reversed = StationQuery(wider.stations.orEmpty().reversed())
        val requests = flowOf(wider, reversed).reportRequests().toList()
        assertEquals(listOf(setOf("KSJC", "KSFO")), requests)
    }

    @Test
    fun aLostFixStopsRequestsUntilFreshDataArrivesEvenForTheSameStations() = runBlocking {
        val requests = flowOf(nearby, StationQuery(), StationQuery(pending = true), nearby)
            .reportRequests().toList()
        assertEquals(listOf(setOf("KSJC"), setOf("KSJC")), requests)
    }

    @Test
    fun aFailedOrCancelledLookupCannotFetchReportsForThePreviousPosition() = runBlocking {
        val requests = flowOf(nearby.copy(pending = true), StationQuery(emptyList()), StationQuery(retry = true))
            .reportRequests().toList()
        assertEquals(emptyList<Set<String>>(), requests)
    }
}
