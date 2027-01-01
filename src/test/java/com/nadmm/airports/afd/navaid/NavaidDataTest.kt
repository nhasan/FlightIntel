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

package com.nadmm.airports.afd.navaid

import com.nadmm.airports.afd.AirportPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavaidDataTest {
    private val ard = Navaid(
        1L, "ARD", "VOR/DME", "Yardley", 40.2533425, -74.9076125,
        "108.20 MHz", "19X", AirportPosition(4.5449f, 264f), 82,
    )

    @Test fun directionFromAirportAndStationRadialAreIndependent() {
        assertEquals("4.5 NM W · 264°\u00a0M", ard.location)
        assertEquals("ARD R-082", ard.radialLabel)
        assertEquals(82, stationRadial(72.027f, 10, "W"))
        assertEquals(297, stationRadial(-72.966f, 10, "W"))
        assertEquals(349, stationRadial(3f, 14, "E"))
        assertEquals(0, stationRadial(-.4f, 0, "E"))
        assertNull(stationRadial(90f, null, "W"))
        assertNull(stationRadial(90f, 5, ""))
        assertNull(stationRadial(Float.NaN, 0, "E"))
    }

    @Test fun onlyAzimuthFacilitiesHaveRadials() {
        for (type in listOf("VOR", "VOR/DME", "VORTAC", "TACAN")) assertTrue(type, type.hasRadials())
        for (type in listOf("NDB", "MARINE NDB", "NDB/DME", "DME", "VOT", "FAN MARKER", "")) {
            assertFalse(type, type.hasRadials())
        }
        val sameSite = ard.copy(position = AirportPosition(0f, 0f), radial = null)
        assertEquals("On-site", sameSite.location)
        assertNull(sameSite.radialLabel)
    }

    @Test fun tuningKeepsUnitsAndFrequencyPrecision() {
        assertEquals("108.20 MHz", navaidFrequency("VOR/DME", "108.20"))
        assertEquals("111.00 MHz", navaidFrequency("VOT", "111"))
        assertEquals("110.55 MHz", navaidFrequency("DME", "110.55"))
        assertEquals("275 kHz", navaidFrequency("NDB", "275.0"))
        assertEquals("301 kHz", navaidFrequency("MARINE NDB", "301"))
        assertEquals("353.5 kHz", navaidFrequency("NDB/DME", "353.50"))
        for (missing in listOf("", "0", "invalid", "-12")) assertNull(navaidFrequency("TACAN", missing))
    }

    @Test fun channelPairingIsLimitedToValidVhfRanges() {
        assertEquals("108.20 MHz", pairedFrequency("19X"))
        assertEquals("108.25 MHz", pairedFrequency("19Y"))
        assertEquals("113.80 MHz", pairedFrequency("85X"))
        assertEquals("117.95 MHz", pairedFrequency("126Y"))
        for (invalid in listOf(null, "", "X", "ABX", "019Z", "1X", "60X", "69Y", "127X")) {
            assertNull(pairedFrequency(invalid))
        }
    }

    @Test fun morseIncludesEveryLetterAndDigitAndExcludesTestSignals() {
        assertEquals("•–  •–•  –••", ard.morse)
        assertEquals("•–•  •  ••  –•", ard.copy(ident = "REIN", type = "TACAN").morse)
        assertEquals("•––––  –––––", morseIdent("10"))
        assertEquals("•", morseIdent("E"))
        assertNull(morseIdent("A?"))
        assertNull(morseIdent(""))
        assertNull(ard.copy(type = "VOT").morse)
        assertNull(ard.copy(type = "FAN MARKER").morse)
    }

    @Test fun missingVoiceAndQualifiedHoursStayDistinct() {
        assertNull(yesNo(""))
        assertNull(yesNo("U"))
        assertEquals("No", yesNo("N"))
        assertEquals("Yes", yesNo("Y"))
        assertEquals("24 hours", navaidHours("24"))
        assertEquals("07:00–23:00", navaidHours("0700-2300"))
        assertEquals("12:00–24:00Z+", navaidHours("1200-2400Z+"))
        assertEquals("0700-2510", navaidHours("0700-2510"))
        assertEquals("17", navaidHours("17"))
        assertEquals("High", serviceVolume("H"))
        assertEquals("Incomplete (V)", serviceVolume("V"))
        assertEquals("Low (VL)", serviceVolume("VL"))
        assertEquals("High (VH)", serviceVolume("VH"))
        assertEquals("Low (DL)", serviceVolume("DL"))
        assertEquals("High (DH)", serviceVolume("DH"))
    }

    @Test fun outletChannelsKeepReceiveAndTransmitSuffixesEvenOnLastField() {
        assertEquals(
            listOf("121.5", "122.1R", "123.6T", "243.0"),
            outletFrequencies("121.5    122.1R   123.6T   243.0"),
        )
        assertEquals(listOf("122.05R"), outletFrequencies("122.05R"))
        assertTrue(outletFrequencies("  ").isEmpty())
    }

    @Test fun sortsKeepDuplicateIdentifiersAndBreakTiesByDistance() {
        val stations = listOf(
            ard.copy(rowId = 2, ident = "AB", name = "Tomhi", type = "NDB", position = AirportPosition(18f, 10f)),
            ard.copy(rowId = 3, ident = "AB", name = "Putny", type = "NDB", position = AirportPosition(2f, 10f)),
            ard, ard.copy(rowId = 4, ident = "RBV", type = "VORTAC", name = "Robbinsville"),
        )
        fun ids(order: NavaidOrder) = order.sort(stations).map { it.rowId.toInt() }
        assertEquals(listOf(3, 1, 4, 2), ids(NavaidOrder.NEAREST))
        assertEquals(listOf(3, 2, 1, 4), ids(NavaidOrder.IDENTIFIER))
        assertEquals(listOf(3, 4, 2, 1), ids(NavaidOrder.NAME))
        assertEquals(listOf(3, 2, 1, 4), ids(NavaidOrder.TYPE))
    }
}
