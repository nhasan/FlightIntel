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

    @Test fun militaryBadgeRequiresBothPrivateUseAndMilitaryOwnership() {
        val privateField = overview(field.copy(use = "PR"))
        for (owner in listOf("MA", "MN", "MR", "CG")) {
            assertTrue(owner, privateField.copy(ownershipType = owner).showMilitaryBadge)
        }
        for (owner in listOf("PU", "PR", "", "M", "XX")) {
            assertFalse(owner, privateField.copy(ownershipType = owner).showMilitaryBadge)
        }
    }

    @Test fun publicAndUnknownUseHideTheMilitaryBadgeEvenWithMilitaryOwnership() {
        for (use in listOf("PU", "", "XX")) {
            val details = overview(field.copy(use = use))
            for (owner in listOf("MA", "MN", "MR", "CG")) {
                assertFalse(owner, details.copy(ownershipType = owner).showMilitaryBadge)
            }
        }
    }

    @Test fun jointUseRequiresThePublishedCivilMilitaryFlag() {
        val charleston = overview(field.copy(icao = "KCHS", faa = "CHS")).copy(ownershipType = "MA", jointUseCode = "Y")
        assertTrue(charleston.showJointUseBadge)
        assertFalse(charleston.showMilitaryBadge)
        for (code in listOf("", "N", "XX")) {
            assertFalse(charleston.copy(jointUseCode = code).showJointUseBadge)
        }
    }

    @Test fun scrolledToolbarShowsIdentifierAndNameWithFaaFallback() {
        assertEquals("KPAO · Palo Alto", overview().toolbarSubtitle)
        assertEquals("4CA3 · Hospital", overview(field.copy(icao = null, faa = "4CA3", name = "Hospital")).toolbarSubtitle)
        assertEquals("KPAO", overview(field.copy(name = "")).toolbarSubtitle)
    }

    @Test fun airportHeaderOmitsRoutineFactsAndWarnsAtTheEndOfTheCycle() {
        assertEquals("", overview().headerWarning(100))
        val current = overview(pattern = 500).copy(cycleEnd = 100)
        assertEquals("", current.headerWarning(99))
        assertEquals("Airport data expired", current.headerWarning(100))
    }

    @Test fun airportHeaderKeepsClosuresVisibleAlongsideExpiredData() {
        val closed = overview(field.copy(status = "CP"))
        assertEquals("Closed Permanently", closed.headerWarning(100))
        val indefinite = overview(field.copy(status = "CI")).copy(cycleEnd = 50)
        assertEquals("Closed Indefinitely · Airport data expired", indefinite.headerWarning(100))
    }

    @Test fun onlyAnOpenSupportedDatisSectionParticipatesInRefresh() {
        val supported = overview(field.copy(icao = null, faa = "SJC"))
        val baseline = listOf(AirportFeed.WEATHER, AirportFeed.NOTAMS, AirportFeed.TFRS)
        assertEquals("KSJC", supported.datis)
        assertEquals(baseline, supported.requestedFeeds(datisExpanded = false))
        assertEquals(baseline, overview().requestedFeeds(datisExpanded = true))
        assertEquals(baseline + AirportFeed.DATIS, supported.requestedFeeds(datisExpanded = true))
        assertTrue(supported.requestedFeeds(false, AirportFeed.DATIS).isEmpty())
        assertTrue(overview().requestedFeeds(true, AirportFeed.DATIS).isEmpty())
        assertEquals(listOf(AirportFeed.DATIS), supported.requestedFeeds(true, AirportFeed.DATIS))
        assertEquals(listOf(AirportFeed.WEATHER), supported.requestedFeeds(true, AirportFeed.WEATHER))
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
        val details = overview().copy(cycleEnd = airportCycleEnd("11/26/2026"))
        assertEquals(Instant.parse("2026-11-26T09:01:00Z").toEpochMilli(), details.cycleStart)
        assertEquals(Instant.parse("2026-12-24T09:01:00Z").toEpochMilli(), details.cycleEnd)
        assertNull(overview().cycleStart)
        assertNull(airportCycleEnd(""))
    }

    @Test fun distinctPrimaryServicesStayVisibleAndCtafCanShareTheTowerChannel() {
        val frequencies = TowerFrequencies(includeAssignments = true).apply {
            add("LCL/P", "118.6")
            add("LCL/P", "118.600 ;RWY 31")
            add("GND/P", "121.7")
            add("GND/P", "121.9")
            add("D-ATIS", "135.275")
            add("ATIS", "126.95")
        }
        val airport = field.copy(channels = frequencies.channels())
        assertEquals(listOf("TWR 118.600", "GND Multiple", "ATIS Multiple"), airport.frequencies)
        assertEquals(listOf(
            AirportFrequency("TWR", "118.600"),
            AirportFrequency("GND", "2 freqs", listOf(
                RadioAssignment("121.700", ""), RadioAssignment("121.900", ""),
            )),
            AirportFrequency("ATIS", "2 freqs", listOf(
                RadioAssignment("126.950", ""), RadioAssignment("135.275", ""),
            )),
            AirportFrequency("CTAF", "118.600"),
            AirportFrequency("UNICOM", "122.950"),
        ), airport.overviewFrequencies())
    }

    @Test fun sharedChannelsKeepEveryPublishedUseOnceInFrequencyOrder() {
        val channels = TowerFrequencies(includeAssignments = true).apply {
            add("LCL/P IC", "121.15 ;RWY 09C/27C")
            add("LCL/P", "120.750 ;RWY 04R/22L")
            add("LC/P", "120.75 ;RWY 10C/28C")
            add("LCL/P", "120.75 ;RWY 04R/22L")
            add("LCL/P", "120.75")
            add("LCL/S", "120.8 ;RWY 28L")
            add("LCL/P", "257.8 ;RWY 10C/28C")
            add("GND/P", "121.85 ;EAST")
            add("GND/P", "121.35 ;WEST")
            add("GND METERING", "121.675")
        }.channels()
        val [tower, ground] = overview(field.copy(channels = channels)).frequencies
        // The grid saves the service code even when the full name fits or the counts match.
        assertEquals("TWR", tower.service)
        assertEquals("GND", ground.service)
        assertEquals(tower.value, ground.value)
        assertEquals("Tower", tower.title)
        assertEquals("2 freqs", tower.value)
        assertEquals(listOf(
            RadioAssignment("120.750", "RWY 04R/22L\nRWY 10C/28C"),
            RadioAssignment("121.150", "IC RWY 09C/27C"),
        ), tower.assignments)
        assertEquals("Ground", ground.title)
        assertEquals(listOf(RadioAssignment("121.350", "West"), RadioAssignment("121.850", "East")), ground.assignments)
    }

    @Test fun arrivalAndDepartureLabelsSurviveAtNonToweredAirportsWithoutInventingMissingUses() {
        val channels = TowerFrequencies(includeAssignments = true).apply {
            add("ATIS", "115.4T ;ARR-SW")
            add("D-ATIS", "128.725 ;ARR/DEP")
            add("ATIS", "117.7T")
            add("ATIS", "273.5 ;DEP")
            add("D-ATIS", "128.725 ;ARR/DEP")
            add("D-ATIS", "NOT AVBL")
        }.channels()
        val atis = field.copy(tower = "N", channels = channels).overviewFrequencies().last()
        assertEquals("ATIS", atis.title)
        assertEquals("3 freqs", atis.value)
        assertEquals(listOf(
            RadioAssignment("115.400", "Arrival · Southwest"),
            RadioAssignment("117.700", ""),
            RadioAssignment("128.725", "Arrival and departure"),
        ), atis.assignments)
    }

    @Test fun listSummariesSkipAssignmentDataAndSingleChannelsStayPlain() {
        val list = TowerFrequencies()
        val details = TowerFrequencies(includeAssignments = true)
        for (source in listOf(list, details)) {
            source.add("ATIS", "125.6 ;ARR")
            source.add("D-ATIS", "125.600 ;DEP")
            assertTrue(source.channels().assignments.isEmpty())
            source.add("ATIS", "134.025 ;DEP")
            assertEquals("Multiple", source.channels().atis)
        }
        assertTrue(list.channels().assignments.isEmpty())
        assertEquals(listOf(
            RadioAssignment("125.600", "Arrival\nDeparture"), RadioAssignment("134.025", "Departure"),
        ), details.channels().assignments["ATIS"])
    }

    @Test fun nonToweredFieldsLeadWithCtafAndUnicomAndOmitMissingServices() {
        val airport = field.copy(tower = "N", channels = AirportChannels("119.000", null, "125.200"))
        assertEquals(listOf("CTAF", "UNICOM", "ATIS"), airport.overviewFrequencies().map { it.service })
        assertEquals(listOf(AirportFrequency("ATIS", "125.200")),
            airport.copy(ctaf = "", unicom = "").overviewFrequencies())
    }

    @Test fun weatherPreviewRequestsOnlyThreeReportsAndKeepsTheWholeCatalogForMapAndList() {
        val stations = List(5) { index ->
            WeatherStation("WX$index", "Field", "", "ASOS", 10, "", "", 0f, distance = index.toFloat())
        }
        val weather = AirportWeather(stations)
        assertEquals(listOf("WX0", "WX1", "WX2"), weather.preview.map { it.id })
        assertEquals(setOf("WX0", "WX1", "WX2"), weather.previewIds)
        assertEquals(stations, weather.stations)
        for (count in 0..3) {
            val nearby = AirportWeather(stations.take(count))
            assertEquals(stations.take(count), nearby.stations)
            assertEquals(count, nearby.preview.size)
        }
        val missing = AirportWeather(null)
        assertNull(missing.stations)
        assertTrue(missing.previewIds.isEmpty())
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

    @Test fun airportPreviewUsesWeatherListPositionsAndKeepsTheOnSiteSensorAndBothFrequencies() {
        val nearby = WeatherStation(
            "KSQL", "San Carlos", "San Carlos, CA", "AWOS-3P", 3, "119.275 · 124.025", "123-555-1111", 0f,
            distance = 7.1f, bearing = 283f,
        )
        val onSite = nearby.copy(id = "KPAO", distance = 0.3f)
        val preview = AirportWeather(listOf(onSite, nearby)).preview
        val origin = overview().stationId
        assertEquals("On-site", preview.first().positionFrom(origin))
        assertEquals("On-site", preview.first().positionFrom("PAO"))
        assertEquals("7.1 NM WNW · 283° M", preview.last().positionFrom(origin)?.replace('\u00a0', ' '))
        assertEquals(nearby.position, nearby.positionFrom(null))
        assertEquals("San Carlos, CA · AWOS-3P", preview.last().subtitle.replace('\u00a0', ' '))
        assertEquals("119.275 · 124.025", preview.last().frequency)
        assertEquals("On-site", nearby.copy(distance = 0f).positionFrom(origin))
        assertNull(nearby.copy(bearing = null).positionFrom(origin))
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
