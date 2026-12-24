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

import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.metar.StationReport
import java.time.Instant
import kotlin.time.Duration.Companion.hours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportOverviewTest {
    private val field = AirportListDataModel(
        siteNumber = "02022.*A", icao = "KPAO", faa = "PAO", name = "Palo Alto", city = "Palo Alto", state = "CA",
        use = "PU", tower = "Y", status = "O", elevation = 6f, ctaf = "118.600", unicom = "122.950", fuel = "",
        latitude = 37.46, longitude = -122.11,
    )
    private val runway = LandingArea("09/27", 3100, 75, "Asphalt · Good", "09", "27", listOf("27"), 90)
    private fun overview(airport: AirportListDataModel = field, pattern: Int? = null) =
        AirportOverview(airport, pattern, null, listOf(runway), emptyList())

    @Test fun identityAndAltitudesUseTheAirportRecord() {
        val details = overview()
        assertEquals("Palo Alto, CA", details.location)
        assertEquals("Public · Towered · Operational", details.description)
        assertEquals("6 ft MSL", details.elevation)
        assertEquals("1,006 ft MSL", details.pattern)
        assertTrue(details.estimated)
        assertEquals("geo:37.46,-122.11?z=16", details.mapUri)
        assertNull(details.datis)
        assertTrue(overview(pattern = 0).estimated)
        val published = overview(field.copy(icao = "KSJC", elevation = -10f), 900)
        assertEquals("KSJC", published.datis)
        assertEquals("KSJC", overview(field.copy(icao = null, faa = "SJC")).datis)
        assertEquals("890 ft MSL", published.pattern)
        assertFalse(published.estimated)
    }

    @Test fun scrolledToolbarShowsIdentifierAndNameWithFaaFallback() {
        assertEquals("KPAO · Palo Alto", overview().toolbarSubtitle)
        assertEquals("4CA3 · Hospital", overview(field.copy(icao = null, faa = "4CA3", name = "Hospital")).toolbarSubtitle)
        assertEquals("KPAO", overview(field.copy(name = "")).toolbarSubtitle)
    }

    @Test fun heliportAndClosedFieldKeepTheirIdentityWithoutInventingData() {
        val details = overview(field.copy(
            icao = null, faa = "4CA3", siteNumber = "02053.*H", tower = "N", use = "PR",
            elevation = null, longitude = null, status = "CI", ctaf = "", unicom = "",
        ))
        assertEquals("4CA3", details.airport.code)
        assertEquals("Palo Alto, CA · Heliport", details.location)
        assertEquals("Private · Non-towered", details.description)
        assertNull(details.elevation)
        assertNull(details.pattern)
        assertNull(details.mapUri)
        assertTrue(details.frequencies.isEmpty())
    }

    @Test fun cycleExpiresAt0901UtcAfter28Days() {
        assertEquals(Instant.parse("2026-12-24T09:01:00Z").toEpochMilli(), airportCycleEnd("11/26/2026"))
        assertNull(airportCycleEnd(""))
    }

    @Test fun distinctPrimaryServicesStayVisibleAndCtafCanShareTheTowerChannel() {
        val frequencies = TowerFrequencies().apply {
            add("LCL/P", "118.6")
            add("LCL/P", "118.600 ;RWY 31")
            add("GND/P", "121.7")
            add("GND/P", "121.9")
            add("D-ATIS", "135.275")
            add("ATIS", "126.95")
        }
        assertEquals(listOf(
            AirportFrequency("TWR", "118.600"), AirportFrequency("GND", "Multiple"),
            AirportFrequency("ATIS", "Multiple"), AirportFrequency("CTAF", "118.600"),
            AirportFrequency("UNICOM", "122.950"),
        ), field.copy(channels = frequencies.channels()).overviewFrequencies())
    }

    @Test fun nonToweredFieldsLeadWithCtafAndUnicomAndOmitMissingServices() {
        val airport = field.copy(tower = "N", channels = AirportChannels("119.000", null, "125.200"))
        assertEquals(listOf("CTAF", "UNICOM", "ATIS"), airport.overviewFrequencies().map { it.service })
        assertEquals(listOf(AirportFrequency("ATIS", "125.200")),
            airport.copy(ctaf = "", unicom = "").overviewFrequencies())
    }

    @Test fun weatherPreviewOnlyOffersMoreWhenThereAreAdditionalStations() {
        val stations = List(5) { index ->
            WeatherStation("WX$index", "Field", "", "ASOS", 10, "", "", 0f, distance = index.toFloat())
        }
        val weather = AirportWeather(stations)
        assertEquals(listOf("WX0", "WX1", "WX2"), weather.preview.map { it.id })
        assertTrue(weather.hasMore)
        assertEquals(5, stations.size)
        for (count in 0..3) {
            val nearby = AirportWeather(stations.take(count))
            assertFalse(nearby.hasMore)
            assertEquals(count, nearby.preview.size)
        }
    }

    @Test fun runwayRowsKeepBothRightTrafficEndsAndOnlyPublishedDimensions() {
        assertEquals("3,100 × 75 ft", runway.dimensions)
        assertEquals("RP 27", runway.traffic)
        assertEquals("RP 09, 27", runway.copy(rightTraffic = listOf("09", "27")).traffic)
        assertEquals("3,100 ft", runway.copy(width = 0).dimensions)
        assertNull(runway.copy(id = "H1").traffic)
        assertNull(runway.copy(rightTraffic = emptyList()).traffic)
    }

    @Test fun surfacePreservesMixedMaterialsAndUnrecognizedPublishedCodes() {
        assertEquals("Asphalt · Gravel · Good", DataUtils.decodeSurfaceType("ASPH/GRVL-G", " · "))
        assertEquals("Concrete · Treated · Fair", DataUtils.decodeSurfaceType("CONC-TRTD-F", " · "))
        assertEquals("PEM · Excellent", DataUtils.decodeSurfaceType("PEM-E", " · "))
        assertEquals("Gravel, Soil, Good", DataUtils.decodeSurfaceType("GRVL-DIRT-G"))
        assertEquals("", DataUtils.decodeSurfaceType(""))
    }

    @Test fun headingUsesPublishedTrueAxisOrTheMagneticRunwayNumber() {
        assertEquals(129, runwayHeading("13/31", 142, 322, -13f))
        assertEquals(129, runwayHeading("13/31", 0, 322, -13f))
        assertEquals(130, runwayHeading("13L/31R", 0, 0, -13f))
        assertNull(runwayHeading("H1", 200, 0, -13f))
        assertNull(runwayHeading("N/S", 0, 0, -13f))
    }

    @Test fun runwayWindsRequireAValidCurrentOnFieldReportWithDirection() {
        val now = 10.hours.inWholeMilliseconds
        val metar = Metar(
            stationId = "KPAO", isValid = true, observationTime = now, windDirDegrees = 148, windSpeedKnots = 10,
        )
        val wind = requireNotNull(metar.runwayWind("KPAO", -13f))
        assertTrue(wind.current(now))
        assertFalse(wind.current(now + 3.hours.inWholeMilliseconds + 1))
        assertFalse(wind.copy(observedAt = 0).current(now))
        assertEquals("Rwy 09 · 7 kt right crosswind", wind.summary(runway))
        assertEquals("Rwy 27 · 7 kt left crosswind · 4 kt gust factor",
            wind.copy(magneticDirection = 225, gust = 18).summary(runway))
        assertEquals("Rwy 09 · No crosswind", wind.copy(magneticDirection = 90).summary(runway))
        assertNull(wind.summary(runway.copy(id = "H1")))
        assertNull(wind.summary(runway.copy(magneticHeading = null)))
        assertNull(metar.runwayWind("KHWD", -13f))
        assertNull(metar.copy(isValid = false).runwayWind("KPAO", -13f))
        assertNull(metar.copy(windDirDegrees = 0).runwayWind("KPAO", -13f))
        assertNull(metar.copy(windSpeedKnots = 0).runwayWind("KPAO", -13f))
    }

    @Test fun airportPreviewKeepsRadioAndCardinalDirectionWithoutTheCourse() {
        val station = WeatherStation(
            "KSQL", "San Carlos", "", "AWOS-3P", 3, "119.275 · 124.025", "123-555-1111", 0f,
            distance = 7.1f, bearing = 283f,
        )
        fun WeatherStation.subtitle() = airportSubtitle("KPAO").replace('\u00a0', ' ')
        assertEquals("AWOS-3P · 7.1 NM WNW · 119.275 · 124.025", station.subtitle())
        assertEquals("AWOS-3P · On-site", station.copy(id = "KPAO", frequency = "").subtitle())
        assertEquals("On-site", station.copy(distance = 0f, sensor = "", frequency = "").subtitle())
        assertEquals("AWOS-3P", station.copy(bearing = null, frequency = "").subtitle())
    }

    @Test fun savedMissingStaleAndFutureReportsCannotSupplyCrosswinds() {
        val now = 10.hours.inWholeMilliseconds
        val metar = Metar(
            stationId = "KPAO", isValid = true, observationTime = now, windDirDegrees = 148, windSpeedKnots = 10,
        )
        val live = StationReport(metar, ReportStatus.AVAILABLE)
        assertEquals("Rwy 09 · 7 kt right crosswind", live.runwayWind("KPAO", -13f, now)?.summary(runway))
        for (status in listOf(ReportStatus.NOT_FETCHED, ReportStatus.FAILED, ReportStatus.UNAVAILABLE)) {
            assertNull(live.copy(status = status).runwayWind("KPAO", -13f, now))
        }
        assertNull(live.copy(metar = null).runwayWind("KPAO", -13f, now))
        assertNull(live.runwayWind("KSQL", -13f, now))
        assertNull(live.runwayWind("KPAO", -13f, now - 1))
        assertNull(live.runwayWind("KPAO", -13f, now + 3.hours.inWholeMilliseconds + 1))
    }
}
