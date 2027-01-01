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

package com.nadmm.airports.wx.utils

import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.WxSymbol
import com.nadmm.airports.wx.metar.Metar
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherSummaryTest {
    private fun String.spaces() = replace('\u00a0', ' ').replace("\u2060", "")

    @Test fun ageUsesObservationTimeAndStaleBeginsAfterThreeHours() {
        val time = 1_700_000_000_000L
        assertEquals("Just now", observationAge(time, time + 59_999))
        assertEquals("8m ago", observationAge(time, time + 8.minutes.inWholeMilliseconds))
        assertEquals("1h 24m ago", observationAge(time, time + 84.minutes.inWholeMilliseconds))
        assertEquals("1d 3h ago", observationAge(time, time + 27.hours.inWholeMilliseconds))
        val threshold = time + 3.hours.inWholeMilliseconds
        assertFalse(isStaleObservation(time, threshold))
        assertTrue(isStaleObservation(time, threshold + 1))
    }

    @Test fun windSeparatesMissingCalmVariableAndGusts() {
        val metar = Metar()
        assertNull(metar.windSummary())
        assertEquals("Calm", metar.copy(windSpeedKnots = 0).windSummary())
        val wind = metar.copy(windSpeedKnots = 12)
        assertEquals("12 kt", wind.windSummary()?.spaces())
        assertEquals("VRB 12 kt", wind.copy(windDirDegrees = 0).windSummary()?.spaces())
        assertEquals("VRB 12 kt", wind.copy(rawText = "KZZZ VRB12KT").windSummary()?.spaces())
        val gusting = wind.copy(windDirDegrees = 80, windGustKnots = 22)
        assertEquals("080° 12G22 kt", gusting.windSummary()?.spaces())
        assertTrue(WxUtils.isWindAvailable(gusting))
        assertFalse(WxUtils.isWindAvailable(wind.copy(windDirDegrees = 0)))
        assertFalse(WxUtils.isWindAvailable(wind.copy(windDirDegrees = 999)))
        assertTrue(WxUtils.isWindAvailable(wind.copy(windDirDegrees = 360)))
    }

    @Test fun cardsAndDecodedReportsKeepStrongWindsAndAdjustOnlyTheSymbolDirection() {
        for (speed in listOf(2, 3, 7, 8, 12, 13, 47, 48, 52, 53, 65, 83, 98, 105, 125)) {
            val metar = Metar(windDirDegrees = 355, windSpeedKnots = speed)
            val symbol = WxUtils.stationSymbol(metar, 12f)
            val report = requireNotNull(windField(355, speed, 0, 12f))
            assertEquals(WindBarb(7, speed), symbol.barb)
            assertEquals(symbol.barb, report.barb)
            assertEquals("N 355° true at $speed kt", report.value)
        }
        assertEquals(WindBarb(0, 20), windField(360, 20, 0, 0f)?.barb)
        assertNull(windField(0, 18, 0, 4f)?.barb)
        assertNull(windField(360, 0, 0, 4f)?.barb)
        assertNull(windField(360, Int.MAX_VALUE, 0, 4f))
    }

    @Test fun temperaturePressureAndWindHaveNoEmptySeparators() {
        assertEquals("", Metar().measurementsSummary())
        val sample = Metar(windSpeedKnots = 8, windDirDegrees = 140, tempCelsius = 20f,
            dewpointCelsius = 10f, altimeterHg = 29.87f)
        assertEquals("140° 8 kt · 68°F/50°F · 29.87\" Hg", sample.measurementsSummary().spaces())
        assertTrue("68°F/\u206050°F" in sample.measurementsSummary())
        assertEquals("Dew 50°F", Metar(dewpointCelsius = 10f).measurementsSummary())
        assertEquals("68°F", Metar(tempCelsius = 20f).measurementsSummary())
    }

    @Test fun conditionsKeepTheLowestCeilingAndSignificantWeather() {
        val report = Metar(
            visibilitySM = 4f, wxList = mutableListOf(WxSymbol("-RA", 0, "Light rain")),
            skyConditions = mutableListOf(SkyCondition.of("FEW", 500), SkyCondition.of("BKN", 1800),
                SkyCondition.of("OVC", 3200)),
        )
        assertEquals("4 SM · Ceiling 1,800 ft · Light rain", report.conditionSummary().spaces())
        assertEquals("", Metar().conditionSummary())
    }

    @Test fun clearIndefiniteMissingAndScatteredSkiesStayDistinct() {
        fun text(sky: String, height: Int = 0) =
            Metar(skyConditions = mutableListOf(SkyCondition.of(sky, height))).conditionSummary().spaces()
        assertEquals("Sky clear", text("SKC"))
        assertEquals("Sky clear", text("CLR"))
        assertEquals("Ceiling indefinite", text("OVX"))
        assertEquals("SCT 1,000 ft", text("SCT", 1000))
        assertEquals("", text("SKM"))
        assertEquals("10+ SM", Metar(visibilitySM = 10.1f).conditionSummary().spaces())
    }

    @Test fun stationCardsKeepWindSeparateFromVisibilityCeilingAndWeather() {
        val report = Metar(
            visibilitySM = 2f, windDirDegrees = 260, windSpeedKnots = 9, windGustKnots = 19,
            skyConditions = mutableListOf(SkyCondition.of("SCT", 500), SkyCondition.of("BKN", 1100)),
            wxList = mutableListOf(WxSymbol("-SN", 0, "Light snow"), WxSymbol("BR", 0, "Mist")),
        )
        assertEquals("260° 9G19 kt", report.measurementsSummary().spaces())
        assertEquals("2 SM · Ceiling 1,100 ft · Light snow · Mist", report.conditionSummary().spaces())
        assertEquals("Calm", Metar(windSpeedKnots = 0).measurementsSummary())
        assertEquals("", Metar().measurementsSummary())
    }
}
