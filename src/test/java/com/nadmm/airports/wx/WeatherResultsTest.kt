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

import com.nadmm.airports.afd.AirportListOrigin
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.metar.StationReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherResultsTest {
    private val first = WeatherStation(
        id = "KAAA", name = "Zulu", location = "Example, CA", sensor = "ASOS", elevationFeet = 100,
        frequency = "120.000", phone = "", declination = -11f, distance = 8.2f, bearing = 103f,
    )
    private val second = first.copy(id = "KBBB", name = "alpha", sensor = "AWOS-3PT", distance = 14.2f)
    private val third = first.copy(id = "KCCC", name = "Bravo", sensor = "AWOS-AV", distance = 1.05f)
    private val fourth = first.copy(id = "KDDD", name = "Delta", sensor = "ASOS/AWOS", distance = null, bearing = null)
    private val stations = listOf(first, second, third, fourth)
    private val reports = mapOf(
        first.id to report("VFR", 4000),
        second.id to report("IFR", 9000),
        third.id to report("VFR", 1000),
    )

    private fun report(category: String, time: Long) =
        StationReport(Metar(isValid = true, flightCategory = category, observationTime = time), ReportStatus.AVAILABLE)

    private fun sortedBy(order: WeatherOrder) =
        WeatherResults(stations, reports, order).rows.map { it.station }

    @Test fun stationLoadingEndsOnAnErrorOrEmptyResultAndStaysOffDuringReportRefresh() {
        val loading = WeatherPageState()
        assertTrue(loading.waitingForStations)
        val failure = loading.copy(message = "Station data unavailable", retry = true)
        assertFalse(failure.waitingForStations)
        assertTrue(failure.copy(message = null).waitingForStations)
        val empty = WeatherResults(emptyList(), emptyMap(), WeatherOrder.NAME)
        assertFalse(loading.copy(results = empty).waitingForStations)
        val loaded = WeatherResults(stations, reports, WeatherOrder.NAME)
        assertFalse(loading.copy(results = loaded, refreshing = true).waitingForStations)
    }

    @Test fun toolbarCountDistinguishesLoadingFromAnEmptySourceAndIncludesMissingReports() {
        assertEquals("", weatherSubtitle(null, null, null))
        assertEquals("0 stations", weatherSubtitle(0, null, null))
        assertEquals("1 station", weatherSubtitle(1, null, null))
        val results = WeatherResults(stations, reports, WeatherOrder.NAME)
        assertEquals("4 stations", weatherSubtitle(results.rows.size, null, null))
    }

    @Test fun stationAtSearchOriginHasNoCourseToItself() {
        assertEquals("On-site", first.copy(distance = 0f, bearing = 12f).position)
        assertEquals("On-site", first.copy(distance = 0f, bearing = null).position)
        assertEquals("1 station · KTTN · 30 NM", weatherSubtitle(1, "KTTN", 30))
    }

    @Test fun airportToolbarKeepsTheRadiusAndWaitsForARealCount() {
        assertEquals("Within 30 NM", nearbyWeatherSubtitle(null, 30))
        assertEquals("0 stations within 30 NM", nearbyWeatherSubtitle(0, 30))
        assertEquals("1 station within 50 NM", nearbyWeatherSubtitle(1, 50))
        assertEquals("8 stations within 50 NM", nearbyWeatherSubtitle(8, 50))
    }

    @Test fun stationHeaderDistinguishesAnOnSiteStationFromOneWithoutCoordinates() {
        val origin = AirportListOrigin.Fixed("123A", "KAAA", 40.0, -74.0, 150.0)
        val airport = WeatherAirport(origin, "Example", 492f)
        val onSite = StationPosition("On-site")
        assertEquals(onSite, first.fromAirport(airport))
        assertEquals(onSite, first.fromAirport(airport.copy(origin = origin.copy(code = "AAA"))))
        assertEquals(onSite, first.airportPosition(airport))
        assertEquals(onSite, second.copy(distance = 0f).airportPosition(airport))
        assertNull(second.fromAirport(airport))
        assertNull(second.copy(latitude = 40.0, longitude = Double.NaN).fromAirport(airport))
        assertNull(second.copy(latitude = 150.0, longitude = 0.0).fromAirport(airport))
        assertNull(second.copy(distance = Float.NaN).airportPosition(airport))
        assertNull(second.copy(bearing = null).airportPosition(airport))
    }

    @Test fun airportRelativeCardsAndReportsIdentifyTheReferenceAndCompareStationElevations() {
        val origin = AirportListOrigin.Fixed("123A", "KMPI", 37.5, -120.0, 609.6)
        val airport = WeatherAirport(origin, "Mariposa", 2000f)
        val station = first.copy(id = "KMCE")
        val nearby = requireNotNull(station.airportPosition(airport))
        assertEquals("KMPI · Mariposa", nearby.airportTitle)
        assertEquals("8.2 NM ESE · 103° M", nearby.course.replace('\u00a0', ' '))
        assertEquals("1,900 ft lower than KMPI", nearby.elevationDifference)
        assertEquals(nearby, station.copy(distance = null, bearing = null).airportPosition(airport, 8.2f, 103f))
        assertEquals("100 ft higher than KMPI", airport.copy(elevationFeet = 0f).elevationDifference(100))
        assertEquals("Same elevation as KMPI", airport.elevationDifference(2000))
        assertEquals("2,010 ft lower than KMPI", airport.elevationDifference(-10))
        assertNull(station.copy(elevationFeet = null).airportPosition(airport)?.elevationDifference)
        assertNull(airport.copy(elevationFeet = Float.NaN).elevationDifference(100))
        assertEquals("KMPI", airport.copy(name = "").title)
        assertEquals("8.2 NM ESE · 103° M", station.positionFrom(null)?.replace('\u00a0', ' '))
    }

    @Test fun stationSearchSubtitleKeepsTheOriginAndRadiusWhileStationsLoad() {
        assertEquals("N87 · 50 NM", weatherSubtitle(null, "N87", 50))
        assertEquals("25 stations · N87 · 50 NM", weatherSubtitle(25, "N87", 50))
        assertEquals("1 station · 30 NM", weatherSubtitle(1, "", 30))
    }

    @Test fun sortByDistanceOrNameUsesStableTieBreaks() {
        assertEquals(listOf(third, first, second, fourth), sortedBy(WeatherOrder.DISTANCE))
        assertEquals(listOf(second, third, fourth, first), sortedBy(WeatherOrder.NAME))
        val same = stations.reversed().map { it.copy(distance = 12f, name = "Same") }
        val results = WeatherResults(same, reports, WeatherOrder.DISTANCE)
        assertEquals(stations.map { it.id }, results.rows.map { it.station.id })
    }

    @Test fun searchedStationBreaksDistanceTiesWithoutChangingOtherSorts() {
        val site = first.copy(id = "CYUL", distance = 0f, isSearchOrigin = true)
        val other = second.copy(id = "CWTQ", distance = 0f)
        val nearby = listOf(other, site)
        fun sorted(order: WeatherOrder) = WeatherResults(nearby, emptyMap(), order).rows.map { it.station }
        assertEquals(listOf(site, other), sorted(WeatherOrder.DISTANCE))
        assertEquals(listOf(other, site), sorted(WeatherOrder.NAME))
    }

    @Test fun latestObservationKeepsMissingTimesLast() {
        assertEquals(listOf(second, first, third, fourth), sortedBy(WeatherOrder.LATEST))
    }

    @Test fun flightCategoryPutsMostRestrictiveFirstAndUnknownLast() {
        val lifr = first.copy(id = "KEEE", distance = 50f)
        val mvfr = first.copy(id = "KFFF", distance = 24f)
        val unknown = first.copy(id = "KGGG", distance = 0.5f)
        val observations = reports + mapOf(
            lifr.id to report("LIFR", 1000).copy(status = ReportStatus.FAILED),
            mvfr.id to report("MVFR", 2000),
            unknown.id to report("UNKN", 3000),
        )
        val results = WeatherResults(
            stations + listOf(unknown, mvfr, lifr), observations, WeatherOrder.CATEGORY,
        )
        assertEquals(listOf(lifr, second, mvfr, third, first, unknown, fourth), results.rows.map { it.station })
    }

    @Test fun categoryTiesUseDistanceThenNameEvenWithoutLocation() {
        val selected = WeatherOrder.CATEGORY
        val nearby = listOf(first.copy(distance = 1f), third)
        val favorites = nearby.map { it.copy(distance = null, bearing = null) }
        assertEquals(nearby, WeatherResults(nearby, reports, selected).rows.map { it.station })
        assertEquals(favorites.reversed(), WeatherResults(favorites, reports, selected).rows.map { it.station })
    }

    @Test fun everySortKeepsAllStationsAndTheSameRefreshIds() {
        val ids = stations.map { it.id }
        for (order in WeatherOrder.entries) {
            val results = WeatherResults(stations, reports, order)
            assertEquals(ids, results.ids)
            assertEquals(ids.sorted(), results.rows.map { it.station.id }.sorted())
        }
    }

    @Test fun exactSensorTypeRemainsInTheStationSubtitle() {
        for (sensor in listOf("ASOS", "AWOS", "AWOS-3", "AWOS-3PT", "AWOS-AV", "ASOS/AWOS")) {
            assertTrue(first.copy(sensor = sensor).subtitle.endsWith(sensor))
        }
    }

    @Test fun locationIsOptionalAndCompactOnBothTabs() {
        assertEquals("8.2 NM ESE · 103° M", first.position?.replace('\u00a0', ' '))
        assertEquals("1.1 NM N · 009° M",
            first.copy(distance = 1.06f, bearing = 9f).position?.replace('\u00a0', ' '))
        assertNull(fourth.position)
        assertNull(first.copy(bearing = null).position)
        assertEquals("100 ft MSL", fourth.elevation?.replace('\u00a0', ' '))
        assertNull(fourth.copy(elevationFeet = null).elevation)
        val results = WeatherResults(listOf(fourth), emptyMap(), WeatherOrder.DISTANCE)
        assertFalse(results.hasDistance)
        assertEquals(WeatherOrder.NAME, results.order)
        assertEquals(fourth, results.rows.single().station)
    }

    @Test fun missingReportsAreUnknownAndSavedOnesKeepTheirCategory() {
        val old = reports.getValue(first.id).copy(status = ReportStatus.FAILED)
        val failed = reports + (first.id to old)
        val results = WeatherResults(stations, failed, WeatherOrder.CATEGORY)
        assertTrue(results.failed)
        assertTrue(results.hasSaved)
        assertEquals(fourth, results.rows.last().station)
        assertEquals(FlightCategory.UNKNOWN, results.rows.last().category)
        assertEquals(FlightCategory.VFR, results.rows.single { it.station == first }.category)
        for (category in FlightCategory.entries) assertEquals(category, FlightCategory.of(category.name))
        assertEquals(FlightCategory.UNKNOWN, FlightCategory.of("UNKN"))
    }
}
