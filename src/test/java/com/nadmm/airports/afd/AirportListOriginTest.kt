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

package com.nadmm.airports.afd

import com.nadmm.airports.ui.map.MapOrigin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportListOriginTest {
    private val field = AirportListDataModel(
        siteNumber = "123A", icao = "KSJC", faa = "SJC", name = "San Jose", city = "San Jose", state = "CA",
        use = "PU", tower = "Y", status = "O", elevation = 43f, ctaf = "", unicom = "", fuel = "", distance = 0f,
    )
    private val area = AirportArea(MapOrigin(37.36, -121.93, 30), field.siteNumber)

    @Test fun fixedOriginKeepsTheSiteSeparateFromThePublishedCode() {
        val origin = fixedAirportOrigin(" 123A ", " KSJC ", "SJC", 37.36, -121.93, 13.1064)
        assertEquals(AirportListOrigin.Fixed("123A", "KSJC", 37.36, -121.93, 13.1064), origin)
        val fallback = fixedAirportOrigin("234A", " ", " 39N ", 0.0, 0.0, -4.0)
        assertEquals(AirportListOrigin.Fixed("234A", "39N", 0.0, 0.0, -4.0), fallback)
        val missingElevation = fixedAirportOrigin("123A", "KSJC", "SJC", 37.36, -121.93, Double.NaN)
        assertEquals(0.0, requireNotNull(missingElevation).altitudeMeters, 0.0)
    }

    @Test fun invalidChildArgumentsCannotBecomeDeviceQueries() {
        for (latitude in listOf(null, -90.1, 90.1, Double.NaN)) {
            assertNull(fixedAirportOrigin("123A", "KSJC", "SJC", latitude, -121.93, 0.0))
        }
        for (longitude in listOf(null, -180.1, 180.1, Double.POSITIVE_INFINITY)) {
            assertNull(fixedAirportOrigin("123A", "KSJC", "SJC", 37.36, longitude, 0.0))
        }
        for (site in listOf(null, " ")) {
            assertNull(fixedAirportOrigin(site, "KSJC", "SJC", 37.36, -121.93, 0.0))
        }
        assertNull(fixedAirportOrigin("123A", null, " ", 37.36, -121.93, 0.0))
    }

    @Test fun fixedAreaExcludesOnlyItsOwnSiteAndUsesUnroundedDistance() {
        val neighbor = field.copy(siteNumber = "777H")
        assertFalse(area.includes(field))
        assertTrue(area.includes(neighbor))
        assertTrue(area.includes(neighbor.copy(distance = 30f)))
        assertFalse(area.includes(neighbor.copy(distance = 30.001f)))
        assertFalse(area.includes(neighbor.copy(distance = null)))
        assertTrue(area.copy(excludeSite = null).includes(field))
    }

    @Test fun returningToTheSameAreaReusesItsQueryAndChangingTheRadiusKeepsTheControls() = withPage {
        val neighbor = field.copy(siteNumber = "777A", distance = 12f)
        toggle(AirportFilter.PUBLIC)
        sort(AirportOrder.CODE)
        load(area = area) { listOf(neighbor) }
        // A second resume before the first job starts must leave that job alone.
        load(area = area.copy()) { emptyList() }
        val loaded = state.first { it.results != null }
        assertEquals(listOf(neighbor), loaded.results?.visible)
        assertEquals(area.origin, loaded.origin)
        val narrower = area.copy(origin = area.origin.copy(radiusNm = 10))
        load(area = narrower) { emptyList() }
        val changed = state.first { it.origin == narrower.origin && it.results != null }
        assertEquals(0, changed.results?.total)
        assertEquals(AirportOptions(AirportOrder.CODE, setOf(AirportFilter.PUBLIC)), changed.results?.options)
    }

    @Test fun aDifferentReferenceAtTheSamePointMustRunItsOwnQuery() = withPage {
        load(area = area) { emptyList() }
        state.first { it.results != null }
        load(area = area.copy(excludeSite = "777H")) { listOf(field) }
        assertEquals(listOf(field), state.first { it.results?.total == 1 }.results?.visible)
    }

    @Test fun favoritesCanChangeWithoutADeviceFix() = withPage {
        val saved = field.copy(distance = null)
        load { listOf(saved) }
        assertEquals(listOf(saved), state.first { it.results != null }.results?.visible)
        load { emptyList() }
        assertNull(state.first { it.results?.total == 0 }.origin)
        load { listOf(saved) }
        assertEquals(listOf(saved), state.first { it.results?.total == 1 }.results?.visible)
    }

    @Test fun losingLocationDiscardsTheFailedLookupBeforeTheNextFix() = withPage {
        val device = area.copy(excludeSite = null)
        load(area = device) { null }
        state.first { it.message != null }
        reset()
        retry()
        load(area = device) { listOf(field) }
        assertEquals(listOf(field), state.first { it.results != null }.results?.visible)
    }

    @Test fun retryReusesTheFailedAreaAndClearingLocationForgetsIt() = withPage {
        var attempts = 0
        val device = area.copy(excludeSite = null)
        load(area = device) { if (++attempts == 1) null else listOf(field) }
        assertEquals(area.origin, state.first { it.message != null }.origin)
        retry()
        assertEquals(listOf(field), state.first { it.results != null }.results?.visible)
        assertEquals(2, attempts)
        map.selectedId = field.siteNumber
        reset()
        assertNull(map.selectedId)
        state.first { it.results == null && it.origin == null }
        load(area = device) { emptyList() }
        assertEquals(0, state.first { it.results != null }.results?.total)
    }

    private fun withPage(check: suspend AirportPage.() -> Unit) = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job())
        try {
            withTimeout(5_000) { AirportPage(scope, AirportOrder.DISTANCE).check() }
        } finally {
            scope.cancel()
        }
    }
}
