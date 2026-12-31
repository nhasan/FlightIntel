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

package com.nadmm.airports.wx.map

import androidx.compose.ui.graphics.Color
import com.nadmm.airports.R
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.WeatherRow
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.WxSymbol
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.metar.StationReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.hours

class StationPlotTest {
    private val station = WeatherStation("KABC", "", "", "ASOS", 500, "", "", 15f)
    private fun plot(metar: Metar?, status: ReportStatus = ReportStatus.AVAILABLE, now: Long = 0) =
        StationPlot(WeatherRow(station, StationReport(metar, status)), now)

    @Test fun fieldsUseAviationUnitsAndPublishedSymbolsInsteadOfCachedResourceIds() {
        val plot = plot(Metar(
            flightCategory = "IFR", tempCelsius = -5f, dewpointCelsius = -10f,
            visibilitySM = .75f, altimeterHg = 30.02f, windDirDegrees = 320, windSpeedKnots = 67, windGustKnots = 84,
            wxList = mutableListOf(WxSymbol("NSW", 98, ""), WxSymbol("-SN", 99, "Light snow")),
            skyConditions = mutableListOf(SkyCondition.of("FEW", 200), SkyCondition.of("BKN", 800),
                SkyCondition("OVC", 3500, 98, "Overcast")),
        ))
        assertEquals("23", plot.temperature)
        assertEquals("14", plot.dewPoint)
        assertEquals("0.75", plot.visibility)
        assertEquals("002", plot.altimeter)
        assertEquals("008", plot.ceiling)
        assertEquals(R.drawable.ovc, plot.sky)
        assertEquals(R.drawable.l_sn, plot.weather)
        assertEquals(Color(0xFFC02000), plot.color)
        val barb = checkNotNull(plot.barb)
        assertEquals(320, barb.degrees)
        assertEquals(1, barb.pennants)
        assertEquals(1, barb.fullBarbs)
        assertTrue(barb.halfBarb)
        assertEquals("G84", plot.gust)
    }

    @Test fun plotColorChangesWhenSkyAndWindStayTheSame() {
        val metar = Metar(
            flightCategory = "VFR", windDirDegrees = 320, windSpeedKnots = 15,
            skyConditions = mutableListOf(SkyCondition.of("OVC", 4800)),
        )
        val first = plot(metar)
        val second = plot(metar.copy(flightCategory = "MVFR", visibilitySM = 4f))
        assertEquals(first.sky, second.sky)
        assertEquals(first.barb, second.barb)
        assertEquals(Color(0xFF00A020), first.color)
        assertEquals(Color(0xFF0090E0), second.color)
    }

    @Test fun noSyntheticCeilingAndNoRoundingOfVisibilityThresholds() {
        val clear = plot(Metar(
            skyConditions = mutableListOf(SkyCondition.of("CLR")), visibilitySM = 10.1f, altimeterHg = 29.9212f,
        ))
        assertEquals("10+", clear.visibility)
        assertEquals("992", clear.altimeter)
        assertNull(clear.ceiling)
        assertEquals(R.drawable.clr, clear.sky)
        val scattered = plot(Metar(skyConditions = mutableListOf(SkyCondition.of("SCT", 3000)), visibilitySM = 10f))
        assertNull(scattered.ceiling)
        assertEquals("10", scattered.visibility)
        val indefinite = Metar(skyConditions = mutableListOf(SkyCondition.of("OVX")))
        assertNull(plot(indefinite).ceiling)
        assertEquals("002", plot(indefinite.copy(vertVisibilityFeet = 200)).ceiling)
        assertEquals("000", plot(indefinite.copy(vertVisibilityFeet = 0)).ceiling)
    }

    @Test fun missingValuesDoNotImplyCalmClearOrAReport() {
        val empty = plot(Metar(tempCelsius = Float.NaN))
        assertNull(empty.temperature)
        assertNull(empty.dewPoint)
        assertNull(empty.visibility)
        assertNull(empty.altimeter)
        assertNull(empty.ceiling)
        assertNull(empty.weather)
        assertNull(empty.barb)
        assertFalse(empty.calm)
        assertFalse(empty.variable)
        assertNull(empty.gust)
        assertEquals(R.drawable.skm, empty.sky)
        val missing = plot(null, ReportStatus.FAILED)
        assertNull(missing.sky)
        assertFalse(missing.saved)
        assertFalse(missing.stale)
    }

    @Test fun calmAndVariableAreDistinctAndNeitherGetsADirectionalBarb() {
        val calm = plot(Metar(windDirDegrees = 0, windSpeedKnots = 0))
        assertTrue(calm.calm)
        assertFalse(calm.variable)
        assertNull(calm.barb)
        for (variable in listOf(Metar(windDirDegrees = 0, windSpeedKnots = 4),
            Metar(rawText = "KABC 190000Z VRB04KT", windSpeedKnots = 4))) {
            assertTrue(plot(variable).variable)
            assertFalse(plot(variable).calm)
            assertNull(plot(variable).barb)
        }
        val north = plot(Metar(windDirDegrees = 360, windSpeedKnots = 10))
        assertEquals(360, north.barb?.degrees)
        assertFalse(north.variable)
    }

    @Test fun stalenessDependsOnObservationTimeEvenWhenFreshlyFetchedOrSaved() {
        val time = 3.hours.inWholeMilliseconds
        val report = Metar(observationTime = 100, fetchTime = time)
        val saved = plot(report, ReportStatus.FAILED, time + 100)
        assertTrue(saved.saved)
        assertFalse(saved.stale)
        val stale = plot(report, now = time + 101)
        assertTrue(stale.stale)
        assertFalse(stale.saved)
        assertTrue(plot(report, ReportStatus.NOT_FETCHED, time + 101).stale)
    }
}
