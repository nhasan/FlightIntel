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

package com.nadmm.airports.wx.progcharts

import com.nadmm.airports.wx.chart.ChartState
import com.nadmm.airports.wx.gfa.GfaForecast
import com.nadmm.airports.wx.icing.IcingForecast
import com.nadmm.airports.wx.sigmet.SigmetCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.minutes

class ProgChartTest {
    private val fetched = Instant.parse("2026-12-22T20:54:17Z").toEpochMilli()
    private val schedule = ProgSchedule.parse(
        """{"prog":[
            {"fore":0,"fhr":0,"vsecs":1797962400,"file":"20261222_18_F000_wpc.geojson"},
            {"fore":6,"fhr":12,"vsecs":1797984000,"file":"20261222_12_F012_wpc.geojson"},
            {"fore":12,"fhr":18,"vsecs":1798005600},
            {"fore":42,"fhr":48,"vsecs":1798113600},
            {"fore":162,"fhr":168,"vsecs":1798545600}
        ]}""", fetched,
    )

    @Test fun usesPublishedGifOffsetsAndValidTimesRatherThanModelHours() {
        assertEquals("date=202612222054", ProgSchedule.query(fetched))
        val analysis = schedule.select(null)
        assertNull(analysis.forecast)
        assertEquals("/data/products/progs/F000_wpc_sfc.gif", analysis.path)
        assertEquals("wx/progchart", analysis.product.cacheDirectory)
        assertTrue(analysis.product.accepts("image/gif", 1000, 720))
        assertFalse(analysis.product.accepts("image/png", 1000, 720))
        assertEquals("F006_wpc_prog.gif", analysis.step(1)?.fileName)
        assertEquals("F042_wpc_prog.gif", schedule.select(1798113600).fileName)
        assertEquals("F162_wpc_prog.gif", schedule.select(1798545600).fileName)
        assertEquals(analysis, schedule.select(1797962400))
        assertEquals(analysis, schedule.select(1234))
    }

    @Test fun arrowsMoveAcrossGapsAndStopAtTheEnds() {
        val analysis = schedule.select(null)
        assertNull(analysis.step(-1))
        val first = requireNotNull(analysis.step(1))
        assertEquals(analysis, first.step(-1))
        assertEquals(1798113600L, first.step(1)?.step(1)?.forecast)
        assertNull(schedule.select(1798545600).step(1))
    }

    @Test fun groupsForecastsByDisplayedDateAndExcludesAnalysis() {
        val utc = ProgChartTimes(schedule, ZoneId.of("UTC"))
        val local = ProgChartTimes(schedule, ZoneId.of("America/New_York"))
        assertNull(utc.day(0))
        assertTrue(utc.periods(null).isEmpty())
        assertEquals("Wed 23", utc.dateLabel(utc.days.first()))
        assertEquals("Wed, Dec 23 · 00:00 UTC", utc.validLabel(1))
        assertEquals(listOf(1, 2), utc.periods(LocalDate.of(2026, 12, 23)))
        assertEquals("Tue, Dec 22 · 19:00 EST", local.validLabel(1))
        assertEquals(listOf(1), local.periods(LocalDate.of(2026, 12, 22)))
        assertEquals(listOf(2), local.periods(LocalDate.of(2026, 12, 23)))
        assertEquals("01:00", local.timeLabel(2))
        assertEquals("Tue, Dec 29 · 12:00 UTC", utc.validLabel(4))
    }

    @Test fun validTimeCanDifferFromTheOffsetAddedToTheAnalysis() {
        val times = ProgSchedule.parse(
            """{"prog":[{"fore":0,"vsecs":1797951600},{"fore":6,"vsecs":1797962400}]}""", fetched,
        )
        val forecast = times.select(1797962400)
        assertEquals("F006_wpc_prog.gif", forecast.fileName)
        assertEquals("Tue, Dec 22 · 18:00 UTC", ProgChartTimes(times, ZoneId.of("UTC")).validLabel(1))
        assertNotEquals(schedule.select(null).cacheName, forecast.cacheName)
    }

    @Test fun repeatedClockTimesRemainDistinctAcrossTheFallBackTransition() {
        val start = Instant.parse("2026-11-01T04:00:00Z").epochSecond
        val periods = (0..2).map { ProgPeriod(it, start + 3600 * it) }
        val times = ProgChartTimes(ProgSchedule(periods, fetched), ZoneId.of("America/New_York"))
        assertEquals("01:00 EDT", times.timeLabel(1))
        assertEquals("01:00 EST", times.timeLabel(2))
    }

    @Test fun rejectsMissingAnalysisAndInvalidOrAmbiguousSchedules() {
        val zero = """{"fore":0,"vsecs":1797962400}"""
        val next = """{"fore":6,"vsecs":1797984000}"""
        for (rows in listOf(
            "", zero, next, "$next,$zero", "$zero,$next,$next", """$zero,{"fore":6}""",
            """$zero,{"fore":6,"vsecs":1797962400}""", """$zero,{"fore":-1,"vsecs":1797984000}""",
            """$zero,{"fore":6,"vsecs":1797984000000}""",
        )) {
            assertTrue(rows, runCatching { ProgSchedule.parse("""{"prog":[$rows]}""", fetched) }.isFailure)
        }
    }

    @Test fun allWeatherChartsExpireAtThirtyMinutes() {
        val expires = fetched + 30.minutes.inWholeMilliseconds
        for (chart in listOf(
            GfaForecast(), SigmetCategory.ALL, IcingForecast(),
            schedule.select(null), schedule.select(schedule.periods[1].validSeconds),
        )) {
            val state = ChartState(chart, "chart", fetched)
            assertTrue(chart.fileName, state.isFresh(expires - 1))
            assertFalse(chart.fileName, state.isFresh(expires))
        }
    }
}
