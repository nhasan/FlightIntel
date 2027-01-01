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

import androidx.lifecycle.SavedStateHandle
import com.nadmm.airports.ui.map.MapOrigin
import com.nadmm.airports.wx.weatherOrigin
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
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
        val sanJose = field.copy(latitude = 37.36, longitude = -121.93)
        assertEquals(13.1064, requireNotNull(sanJose.fixedOrigin()).altitudeMeters, 0.0001)
        val origin = fixedAirportOrigin(" 123A ", " KSJC ", "SJC", 37.36, -121.93, 13.1064)
        assertEquals(AirportListOrigin.Fixed("123A", "KSJC", 37.36, -121.93, 13.1064), origin)
        val fallback = fixedAirportOrigin("234A", " ", " 39N ", 0.0, 0.0, -4.0)
        assertEquals(AirportListOrigin.Fixed("234A", "39N", 0.0, 0.0, -4.0), fallback)
        val missingElevation = fixedAirportOrigin("123A", "KSJC", "SJC", 37.36, -121.93, Double.NaN)
        assertEquals(0.0, requireNotNull(missingElevation).altitudeMeters, 0.0)
    }

    @Test fun nearbyWeatherUsesTheFieldElevationInMetersAndTheSelectedAirportAsItsOrigin() {
        val high = field.copy(latitude = 37.36, longitude = -121.93, elevation = 5280f)
        val origin = requireNotNull(high.fixedOrigin())
        val weather = requireNotNull(origin.weatherOrigin(30))
        assertFalse(weather.isStation)
        assertEquals("KSJC", weather.id)
        assertEquals(1609.344, weather.altitude, .001)
        assertEquals(area.origin, weather.area)
        val low = high.copy(icao = "", faa = "39N", elevation = -30f)
        val fallback = requireNotNull(low.fixedOrigin()?.weatherOrigin(50))
        assertEquals("39N", fallback.id)
        assertEquals(-9.144, fallback.altitude, .001)
        assertEquals(MapOrigin(37.36, -121.93, 50), fallback.area)
        assertNull(origin.weatherOrigin(0))
        assertNull(high.copy(latitude = Double.NaN).fixedOrigin()?.weatherOrigin(30))
    }

    @Test fun nearbyFavoritesAndFullSearchRestoreTheirOwnControlsWithoutRowsOrLocation() = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job())
        try {
            val saved = SavedStateHandle()
            val nearby = AirportPage(scope, AirportSource.NEARBY, saved)
            val favorites = AirportPage(scope, AirportSource.FAVORITES, saved)
            val search = AirportPage(scope, AirportSource.SEARCH, saved)
            nearby.sort(AirportOrder.CODE)
            nearby.toggle(AirportFilter.TOWERED)
            favorites.toggle(AirportFilter.FUEL)
            search.load(AirportSearch("San", true)) { listOf(field) }
            search.sort(AirportOrder.LONGEST_RUNWAY)
            search.toggle(AirportFilter.PUBLIC)
            val restored = SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) })
            suspend fun options(source: AirportSource): AirportOptions {
                val page = AirportPage(scope, source, restored)
                assertNull(page.state.value.results)
                assertNull(page.state.value.origin)
                if (source == AirportSource.SEARCH) page.load(AirportSearch("San", true)) { listOf(field) }
                else page.load { listOf(field) }
                return withTimeout(5000) { checkNotNull(page.state.first { it.results != null }.results).options }
            }
            assertEquals(AirportOptions(AirportOrder.CODE, setOf(AirportFilter.TOWERED)), options(AirportSource.NEARBY))
            assertEquals(AirportOptions(AirportOrder.NAME, setOf(AirportFilter.FUEL)), options(AirportSource.FAVORITES))
            assertEquals(AirportOptions(AirportOrder.LONGEST_RUNWAY, setOf(AirportFilter.PUBLIC)), options(AirportSource.SEARCH))
        } finally {
            scope.cancel()
        }
    }

    @Test fun retryDistinguishesNoMatchesFromUnavailableAirportData() = withPage(AirportSource.SEARCH) {
        for (submitted in listOf(false, true)) {
            val request = AirportSearch("ZZZZZ", submitted)
            load(request) { null }
            val failed = state.first { it.message != null }
            assertEquals(request, failed.request)
            assertNull(failed.results)

            load(request) { emptyList() }
            val empty = state.first { it.results != null }
            assertEquals(request, empty.request)
            assertNull(empty.message)
            assertEquals(0, empty.results?.total)
        }
    }

    @Test fun newSearchDropsPreviousControlsAndASupersededReadCannotPublish() = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job())
        val started = CompletableDeferred<Unit>()
        val finish = CountDownLatch(1)
        try {
            val page = AirportPage(scope, AirportSource.SEARCH, SavedStateHandle())
            val first = AirportSearch("San", true)
            val second = AirportSearch("Trenton", true)
            page.load(first) {
                started.complete(Unit)
                check(finish.await(10, TimeUnit.SECONDS))
                listOf(field)
            }
            withTimeout(5000) { started.await() }
            page.toggle(AirportFilter.PUBLIC)
            page.sort(AirportOrder.NAME)
            page.load(first) { error("The pending query should be reused") }
            page.load(second) { emptyList() }
            val loaded = withTimeout(5000) { page.state.first { it.results != null } }
            assertEquals(AirportOptions(AirportOrder.RELEVANCE), loaded.results?.options)
            assertEquals(second, loaded.request)
            assertEquals(0, loaded.results?.total)
            // Let the cancelled IO finish before asserting that the second query is still reusable.
            val oldReads = scope.coroutineContext.job.children.filter(Job::isCancelled).toList()
            assertTrue(oldReads.isNotEmpty())
            finish.countDown()
            withTimeout(5_000) { oldReads.joinAll() }
            page.load(second) { error("The finished query should be reused") }
            page.reset()
            val cleared = withTimeout(5000) { page.state.first { it.request == null && it.results == null } }
            assertNull(cleared.message)
        } finally {
            finish.countDown()
            scope.cancel()
        }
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

    @Test fun fixedAreaLoadsTheReferenceAndUsesUnroundedDistance() {
        val neighbor = field.copy(siteNumber = "777H")
        assertTrue(area.includes(field))
        assertTrue(area.includes(neighbor))
        assertTrue(area.includes(neighbor.copy(distance = 30f)))
        assertFalse(area.includes(neighbor.copy(distance = 30.001f)))
        assertFalse(area.includes(neighbor.copy(distance = null)))
        assertTrue(area.copy(referenceSite = null).includes(field))
    }

    @Test fun onlyTheReferenceIsExemptFromFiltersAndExcludedFromTheCount() = withPage {
        val reference = field.copy(bearing = 180f, mapRunways = listOf(AirportRunway("12L/30R", 11000, 139, "CONC")))
        val neighbor = field.copy(siteNumber = "777H")
        load(area = area) { listOf(reference, neighbor) }
        val results = checkNotNull(state.first { it.results != null }.results)
        assertEquals(listOf(neighbor), results.visible)
        assertEquals("1 airport", results.countLabel)
        val plotted = reference.copy(distance = null, bearing = null, isSearchOrigin = true)
        assertEquals(listOf(neighbor, plotted), results.mapRows)
        assertNull(plotted.position)
        toggle(AirportFilter.FUEL)
        val filtered = checkNotNull(state.first { it.results?.visible?.isEmpty() == true }.results)
        assertEquals("0 of 1 airport", filtered.countLabel)
        assertEquals(listOf(plotted), filtered.mapRows)
    }

    @Test fun referenceCanBeTheOnlyMarkerButDeviceResultsHaveNoReference() {
        val options = AirportOptions(AirportOrder.DISTANCE)
        val fixed = AirportResults(listOf(field), options, field.siteNumber)
        assertEquals(0, fixed.total)
        assertTrue(fixed.visible.isEmpty())
        assertTrue(fixed.mapRows.single().isSearchOrigin)
        val device = AirportResults(listOf(field), options)
        assertEquals(1, device.total)
        assertEquals(listOf(field), device.mapRows)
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

    @Test fun aNewEditionUpdatesTheSameAreaWithoutResettingFiltersOrMap() = withPage {
        val old = field.copy(name = "Old name")
        sort(AirportOrder.CODE)
        toggle(AirportFilter.PUBLIC)
        map.selectedId = field.siteNumber
        load(area = area, revision = 1) { listOf(old) }
        state.first { it.results != null }
        load(area = area, revision = 2) { listOf(field) }
        val updated = state.first { it.results?.mapRows?.singleOrNull()?.name == field.name }
        assertEquals(0, updated.results?.total)
        assertEquals(AirportOptions(AirportOrder.CODE, setOf(AirportFilter.PUBLIC)), updated.results?.options)
        assertEquals(field.siteNumber, map.selectedId)
    }

    @Test fun aDifferentReferenceAtTheSamePointMustRunItsOwnQuery() = withPage {
        load(area = area) { emptyList() }
        state.first { it.results != null }
        load(area = area.copy(referenceSite = "777H")) { listOf(field) }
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
        val device = area.copy(referenceSite = null)
        load(area = device) { null }
        state.first { it.message != null }
        reset()
        retry()
        load(area = device) { listOf(field) }
        assertEquals(listOf(field), state.first { it.results != null }.results?.visible)
    }

    @Test fun retryReusesTheFailedAreaAndClearingLocationForgetsIt() = withPage {
        var attempts = 0
        val device = area.copy(referenceSite = null)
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

    private fun withPage(
        source: AirportSource = AirportSource.NEARBY, check: suspend AirportPage.() -> Unit,
    ) = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job())
        try {
            withTimeout(5_000) { AirportPage(scope, source, SavedStateHandle()).check() }
        } finally {
            scope.cancel()
        }
    }
}
