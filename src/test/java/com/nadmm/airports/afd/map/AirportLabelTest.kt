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

package com.nadmm.airports.afd.map

import com.nadmm.airports.afd.AirportChannels
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.afd.AirportRunway
import com.nadmm.airports.afd.AirportRunways
import com.nadmm.airports.afd.AirportWeatherChannel
import com.nadmm.airports.afd.TowerFrequencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportLabelTest {
    private val field = AirportListDataModel(
        siteNumber = "123A", icao = "KPAO", faa = "PAO", name = "Palo Alto", city = "Palo Alto",
        state = "CA", use = "PU", tower = "Y", status = "O", elevation = 6f,
        ctaf = "118.600", unicom = "122.950", fuel = "100LL",
        channels = AirportChannels("118.600", "125.000", listOf("135.275")),
        longestRunway = AirportRunway("13/31", 2441, 142),
        lightingSchedule = "SEE RMK", hasRunwayLights = true,
        rightTraffic = listOf("31"), towerHours = "0700-2100",
    )

    @Test fun mapUsesThePublishedFaaIdentifierWhileTheCardKeepsIcao() {
        val airport = field.copy(icao = "PASY", faa = "SYA", name = "Eareckson A S")
        val marker = AirportMarker(airport)
        val label = AirportLabel(airport)
        assertEquals(listOf("SYA"), marker.identifier.lines)
        assertEquals("SYA", label.compact.first())
        assertEquals("SYA", label.radio.first())
        assertEquals("EARECKSON A S (SYA)", label.full.first())
        assertEquals("PASY", marker.airport.code)
        assertEquals(airport.siteNumber, marker.id)
    }

    @Test fun fieldLineUsesSeventyFeetAsTheBreakpointAndPreservesPublishedLength() {
        assertEquals(58, runwayHundreds(5869))
        assertEquals(59, runwayHundreds(5870))
        assertEquals(59, runwayHundreds(5900))
        assertEquals(119, runwayHundreds(11870))
        assertEquals(listOf("PAO", "6 *L 24"), AirportLabel(field).compact)
        assertEquals(2441, field.longestRunway?.lengthFeet)
    }

    @Test fun fullLabelShowsCommonTowerFrequencyOnceWithHoursAndPreservesAtisPrecision() {
        val airport = field.copy(weatherChannel = AirportWeatherChannel("AWOS-3", "125.125"))
        val label = AirportLabel(airport)
        assertEquals(listOf("PAO", "CT 118.6★ 🅒", "6 *L 24"), label.radio)
        assertEquals(listOf("PALO ALTO (PAO)", "CT 118.6★ 🅒", "ATIS 135.275", "6 *L 24  122.95", "RP 31"), label.full)
        val fullTime = AirportLabel(field.copy(towerHours = "24", channels = AirportChannels("Multiple", null, emptyList())))
        assertTrue("CT Multiple" in fullTime.full)
        assertTrue("118.6 🅒" in fullTime.full)
        assertFalse(fullTime.full.any { it.startsWith("RP") })
    }

    @Test fun sfoListsEveryDistinctAtisChannelOnTheMapButKeepsTheCardCompact() {
        val channels = TowerFrequencies().apply {
            add("D-ATIS", "118.85")
            add("D-ATIS", "113.7")
            add("D-ATIS", "115.8")
            add("ATIS", "113.700T")
            add("ATIS", "273.5")
        }.channels()
        val airport = field.copy(
            faa = "SFO", icao = "KSFO", name = "San Francisco Intl", channels = channels,
            weatherChannel = AirportWeatherChannel("ASOS", "125.125"),
        )
        val lines = AirportLabel(airport).full
        assertEquals(listOf("ATIS 113.7  115.8  118.85"), lines.filter { it.startsWith("ATIS ") })
        assertFalse(lines.any { it.contains("Multiple") || it.startsWith("ASOS ") })
        assertTrue("ATIS Multiple" in airport.frequencies)
        assertTrue(channels.assignments.isEmpty())
    }

    @Test fun nonToweredFieldSeparatesAdvisoryFrequenciesAndShowsOnFieldWeather() {
        val airport = field.copy(
            icao = null, tower = "N", ctaf = "122.800", unicom = "122.8", channels = null,
            weatherChannel = AirportWeatherChannel("AWOS-3", "127.275"),
            lightingSchedule = "SS-SR", rightTraffic = listOf("13", "31"),
        )
        assertEquals(listOf("PALO ALTO (PAO)", "AWOS-3 127.275", "6 L 24  122.8 🅒", "RP 13,31"),
            AirportLabel(airport).full)
        val different = AirportLabel(airport.copy(ctaf = "123.000"))
        assertTrue("6 L 24  122.8" in different.full)
        assertTrue("123.0 🅒" in different.full)
        assertEquals("UNICOM 122.8", AirportLabel(airport.copy(ctaf = "")).radio[1])
    }

    @Test fun missingFactsLeaveAnExplicitAdvisoryAndDoNotImplyTowerHours() {
        val airport = field.copy(
            elevation = null, hasRunwayLights = false, longestRunway = null, towerHours = "SEE RMRKS",
            weatherChannel = AirportWeatherChannel("ASOS", "395"), channels = null,
        )
        assertEquals(listOf("PALO ALTO (PAO)", "UNICOM 122.95", "118.6 🅒"), AirportLabel(airport).full)
        val tower = AirportLabel(airport.copy(channels = field.channels))
        assertEquals("CT 118.6 🅒", tower.full[1])
    }

    @Test fun lightsRequireRunwayEvidenceAndMissingValuesStayDistinctFromSeaLevel() {
        fun data(airport: AirportListDataModel) = AirportLabel(airport).compact.last()
        assertEquals("00 – 24", data(field.copy(elevation = 0f, lightingSchedule = "SS-SR", hasRunwayLights = false)))
        assertEquals("MINUS 14 *L 24", data(field.copy(elevation = -14f, lightingSchedule = "")))
        assertEquals("– *L 24", data(field.copy(elevation = null)))
        assertEquals("6 – –", data(field.copy(longestRunway = null, hasRunwayLights = false)))
        assertEquals(listOf("PAO"), AirportLabel(field.copy(
            elevation = null, longestRunway = null, hasRunwayLights = false,
        )).compact)
    }

    @Test fun privateHeliportsAndClosedFieldsDoNotGetMisleadingRunwayData() {
        val privateAirport = field.copy(use = "PR")
        assertEquals(listOf("PAO Pvt", "6 – 24"), AirportLabel(privateAirport).compact)
        val heliport = AirportLabel(privateAirport.copy(siteNumber = "123H"))
        assertEquals(listOf("PAO Pvt", "6"), heliport.compact)
        assertFalse(heliport.full.any { it.startsWith("RP") })
        val closed = AirportLabel(field.copy(status = "CI"))
        assertEquals(listOf("PAO", "CLOSED"), closed.compact)
        assertEquals(listOf("PALO ALTO (PAO)", "CLOSED"), closed.full)
    }

    @Test fun shorterRunwayContributesLightingAndBothRightTrafficEndsButPadsDoNot() {
        val field = AirportRunways()
        field.add("H1", 7000, 60, 0, 0, "MED", "H1", null)
        field.add("09/27", 6000, 60, 91, 271, "", null, "27")
        assertFalse(field.hasEdgeLights)
        field.add("01/19", 2200, 50, 12, 192, "LOW", "01", "19")
        field.add("01/19", 2200, 50, 12, 192, "LOW", "01", null)
        assertEquals("09/27", field.runway?.id)
        assertTrue(field.hasEdgeLights)
        assertEquals(listOf("01", "19", "27"), field.rightTraffic.toList())
    }
}
