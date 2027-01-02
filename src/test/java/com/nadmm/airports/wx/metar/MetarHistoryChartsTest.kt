/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.wx.metar

import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.StationDetails
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.utils.WindBarb
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetarHistoryChartsTest {
    private val clear = Metar(
        observationTime = 100, flightCategory = "VFR", visibilitySM = 10f,
        skyConditions = mutableListOf(SkyCondition.of("CLR")),
    )

    @Test fun plotUsesElapsedTimeForIrregularReportsAndDoesNotFillMissingHours() {
        val special = clear.copy(observationTime = 120, metarType = "SPECI", flightCategory = "IFR", visibilitySM = 2.5f)
        val missing = Metar(observationTime = 250)
        val plot = HistoryPlot(listOf(clear, special, missing, clear.copy(observationTime = 950)), 0, 1000)
        assertEquals(listOf(0.1f, 0.12f, 0.25f, 0.95f), plot.positions)
        assertEquals(listOf("VFR", "MVFR", "IFR", "LIFR", "Unknown"), plot.category.labels)
        assertEquals(listOf(0f, 2f, 4f, 0f), plot.category.rows)
        assertEquals(listOf(0f, 1.5f, null, 0f), plot.visibility.rows)
        assertEquals(listOf(0f, 0f, null, 0f), plot.ceiling.rows)
        assertEquals(1, plot.nearest(0.121f, plot.visibility, 0f))
        assertEquals(1, plot.nearest(0.25f, plot.visibility, 0f))
        assertEquals(2, plot.nearest(0.25f, plot.category, 0f))
        assertEquals(3, plot.nearest(1f, plot.category, 2f))
    }

    @Test fun sameTimeReportsCanBeSelectedByTheHeightOfTheTappedPoint() {
        val special = clear.copy(metarType = "SPECI", flightCategory = "IFR", visibilitySM = 2f)
        val plot = HistoryPlot(listOf(clear, special), 0, 200)
        assertEquals(0, plot.nearest(0.5f, plot.category, 0f))
        assertEquals(1, plot.nearest(0.5f, plot.category, 2f))
        assertEquals(1, plot.nearest(0.51f, plot.visibility, 1.5f))
    }

    @Test fun windUsesSustainedSpeedAndStationDeclinationButReportsTrueDirectionAndGusts() {
        val station = WeatherStation("KAAA", "Example", "City, CA", "ASOS", 16, "", "", -11f)
        val gusting = clear.copy(windDirDegrees = 280, windSpeedKnots = 12, windGustKnots = 20)
        val plot = HistoryPlot(listOf(gusting), 0, 200, StationDetails(station, emptyList()))
        val symbol = checkNotNull(plot.wind.symbols.single())
        assertEquals("W 280° true at 12 kt G20", symbol.reading)
        assertEquals(WindBarb(269, 12), symbol.barb)
        assertEquals(null, symbol.label)
        assertEquals(0, plot.wind.hit(0, 0.2f, 0.5f))
    }

    @Test fun calmVariableUnknownAndMissingWindsNeverGetDirectionalBarbs() {
        val reports = listOf(
            clear.copy(windSpeedKnots = 0),
            clear.copy(windSpeedKnots = 7, windDirDegrees = 0),
            clear.copy(windSpeedKnots = 5, rawText = "METAR KAAA 020100Z VRB05KT"),
            clear.copy(windSpeedKnots = 6),
            clear,
        ).mapIndexed { i, report -> report.copy(observationTime = i * 100L) }
        val wind = HistoryPlot(reports, 0, 400).wind
        assertEquals(
            listOf("Calm", "Variable at 7 kt", "Variable at 5 kt", "6 kt", null),
            wind.symbols.map { it?.reading },
        )
        assertTrue(wind.symbols.all { it?.barb == null })
        assertEquals(listOf(null, "VRB", "VRB", "?", null), wind.symbols.map { it?.label })
        assertEquals(listOf(3, 2, 1, 0), wind.visible(4, 0.1f))
        assertEquals(null, wind.hit(4, 0.1f, 1f))
    }

    @Test fun denseWindSymbolsKeepTheSelectedReportAtItsTimeAndOnlyVisibleSymbolsAcceptTaps() {
        val reports = listOf(5L, 20L, 21L, 21L, 27L, 82L, 93L).map {
            clear.copy(observationTime = it, windDirDegrees = 360, windSpeedKnots = 8)
        }
        val plot = HistoryPlot(reports, 0, 100)
        val wind = plot.wind
        assertEquals(listOf(6, 2, 0), wind.visible(2, 0.14f))
        assertEquals(2, wind.hit(2, 0.14f, 0.21f))
        assertEquals(3, wind.hit(3, 0.14f, 0.21f))
        assertEquals(null, wind.hit(2, 0.14f, 0.5f))
        assertEquals(listOf(6, 5, 4, 2, 0), wind.visible(2, 0.04f))
        assertEquals(7, wind.symbols.size)
    }

    @Test fun noCeilingIsDistinctFromAnUnknownSkyAndIndefiniteOrNumericCeilings() {
        val broken = clear.copy(skyConditions = mutableListOf(SkyCondition.of("FEW", 500), SkyCondition.of("BKN", 2500)))
        val obscured = clear.copy(skyConditions = mutableListOf(SkyCondition.of("OVX")))
        val vertical = obscured.copy(vertVisibilityFeet = 750)
        val plot = HistoryPlot(listOf(clear, broken, obscured, vertical, Metar()), 0, 200)
        assertEquals(listOf("None", "3,000", "1,500", "0"), plot.ceiling.labels)
        assertEquals(0f, plot.ceiling.rows.first())
        assertFalse(plot.ceiling.hasStem(0f))
        assertTrue(plot.ceiling.hasStem(1f))
        assertEquals(2.5f, plot.ceiling.rows[3])
        assertEquals(null, plot.ceiling.rows[2])
        assertEquals(null, plot.ceiling.rows[4])
        assertEquals("No ceiling", clear.historyCeiling)
        assertEquals("Indefinite", obscured.historyCeiling)
        assertEquals("Vertical visibility 750 ft AGL", vertical.historyCeiling)
        assertEquals("2,500 ft AGL", broken.historyCeiling)
        assertEquals("Not reported", Metar().historyCeiling)
        assertEquals("Not reported", clear.copy(skyConditions = mutableListOf(SkyCondition.of("OVC"))).historyCeiling)
    }

    @Test fun visibilityLimitsRemainDistinctFromNumbersIncludingZero() {
        val automated = clear.copy(flags = mutableSetOf(MetarFlag.AUTOMATED_STATION))
        val aboveTen = clear.copy(visibilitySM = 10.1f)
        val zero = clear.copy(visibilitySM = 0f)
        val plot = HistoryPlot(listOf(clear, automated, aboveTen, zero, Metar()), 0, 200)
        assertEquals(listOf("10+", "10", "5", "0"), plot.visibility.labels)
        assertEquals(listOf(1f, 0f, 0f, 3f, null), plot.visibility.rows)
        assertEquals("10 SM", clear.historyVisibility)
        assertEquals("10+ SM", automated.historyVisibility)
        assertEquals("10+ SM", aboveTen.historyVisibility)
        assertEquals("0 SM", zero.historyVisibility)
        assertEquals("Not reported", clear.copy(visibilitySM = Float.NaN).historyVisibility)
    }

    @Test fun oneObservationRemainsSelectableWithoutPresentingMissingValuesAsZero() {
        val plot = HistoryPlot(listOf(Metar(observationTime = 100)), 100, 100)
        assertEquals(listOf(0f), plot.positions)
        assertEquals(0, plot.nearest(0.8f, plot.category, 0f))
        assertEquals(null, plot.nearest(0.8f, plot.ceiling, 0f))
        assertTrue(plot.ceiling.labels.isEmpty())
        assertTrue(plot.visibility.labels.isEmpty())
    }

    @Test fun ticksFollowElapsedTimeThroughMidnightAndTheRepeatedLocalHour() {
        val start = Instant.parse("2027-11-07T03:00:00Z").toEpochMilli()
        val end = Instant.parse("2027-11-07T09:00:00Z").toEpochMilli()
        assertEquals(
            listOf("23:00 EDT", "00:30 EDT", "01:00 EST", "02:30 EST", "04:00 EST"),
            historyTicks(start, end, ZoneId.of("America/New_York")),
        )
        assertEquals(listOf("03:00", "04:30", "06:00", "07:30", "09:00"), historyTicks(start, end, ZoneId.of("UTC")))
    }
}
