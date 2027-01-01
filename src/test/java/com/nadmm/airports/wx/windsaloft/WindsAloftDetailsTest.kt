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

package com.nadmm.airports.wx.windsaloft

import com.nadmm.airports.wx.utils.WindBarb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class WindsAloftDetailsTest {
    private val hour = Instant.parse("2026-12-22T23:00:00Z").toEpochMilli()
    private val utc = ZoneId.of("UTC")
    private fun forecast(base: Long = hour, offsets: List<Int> = listOf(0, 6, 12, 24)) =
        WindsAloft("KSJC", base + 123_000, offsets.map { offset ->
            val rows = WindsAloftBuilder.ALTITUDES_FT.map { altitude ->
                WindsAloftRow(altitude, 350, altitude / 1000 + offset, if (altitude == 3000) null else offset - 6)
            }
            WindsAloftForecast(base + offset * forecastHourMillis, offset, rows)
        })

    @Test fun forecastTitleIdentifiesTheStationEvenWhenItsNameIsUnavailable() {
        assertEquals("Denver Intl (KDEN)", windsForecastTitle("KDEN", "Denver Intl"))
        for (name in listOf(null, "  ", "KDEN", "kden")) {
            assertEquals("Forecast for KDEN", windsForecastTitle("KDEN", name))
        }
    }

    @Test fun alignedAltitudesRetainTheRightWindsWhenChangingPeriods() {
        val details = WindsAloftDetails(forecast(offsets = listOf(12, 6, 0, 24)), hour, utc)
        assertEquals(listOf("Now", "+6h", "+12h", "+24h"), details.periods.map { it.label })
        assertEquals("Dec 22, 23:02 UTC", details.fetched)
        assertEquals("Dec 23, 05:00 UTC", details.periods[1].timestamp)
        assertEquals("Dec 23, 23:00 UTC", details.periods[3].timestamp)
        assertEquals(2, details.selectedIndex(12))
        assertEquals(WindsAloftBuilder.ALTITUDES_FT, details.levels.map { it.altitude })
        val level = details.levels[2]
        assertEquals("9,000 ft", level.label)
        assertEquals(listOf("9 kt", "15 kt", "21 kt", "33 kt"), level.readings.map { it.speed })
        assertEquals(listOf("−6°C", "0°C", "+6°C", "+18°C"), level.readings.map { it.temperature })
    }

    @Test fun localTimeIncludesTheZoneOnBothSidesOfDaylightSaving() {
        val transition = Instant.parse("2026-11-01T05:00:00Z").toEpochMilli()
        val local = WindsAloftDetails(forecast(transition), transition, ZoneId.of("America/New_York"))
        assertEquals("Nov 1, 01:02 EDT", local.fetched)
        assertEquals("Nov 1, 01:00 EDT", local.periods.first().timestamp)
        assertEquals("Nov 1, 06:00 EST", local.periods[1].timestamp)
        assertEquals("+6h", local.periods[1].label)
    }

    @Test fun savedDataUsesActualOffsetsAndMissingPeriodsDoNotShiftColumns() {
        val old = WindsAloftDetails(forecast(), hour + forecastHourMillis, utc)
        assertEquals(listOf("−1h", "+5h", "+11h", "+23h"), old.periods.map { it.label })
        assertEquals("Dec 22, 23:00 UTC", old.periods.first().timestamp)
        val partial = WindsAloftDetails(forecast(offsets = listOf(6, 24)), hour, utc)
        assertEquals(1, partial.selectedIndex(0))
        assertFalse(partial.periods.first().available)
        assertEquals(3, partial.selectedIndex(24))
        assertEquals(listOf("—", "15 kt", "—", "33 kt"), partial.levels[2].readings.map { it.speed })
    }

    @Test fun aMissingSelectedPeriodFallsBackToAnAvailableChipWithoutShiftingOffsets() {
        val partial = WindsAloftDetails(forecast(offsets = listOf(24, 6)), hour, utc)
        assertEquals(listOf(false, true, false, true), partial.periods.map { it.available })
        val fallback = partial.periods[partial.selectedIndex(12)]
        assertEquals("+6h", fallback.label)
        assertTrue(fallback.available)
        val complete = WindsAloftDetails(forecast(), hour + forecastHourMillis, utc)
        assertEquals("+11h", complete.periods[complete.selectedIndex(12)].label)
    }

    @Test fun onlyAltitudesWithAReadingOfferComparison() {
        val empty = WindsReading(WindsAloftRow(3000, hasWind = false))
        val missing = WindsReading(null)
        val level = WindsLevel(3000, "3,000 ft", listOf(empty, missing, empty, empty))
        assertFalse(level.hasValues)
        val variable = WindsReading(WindsAloftRow(3000, lightAndVariable = true))
        assertTrue(level.copy(readings = listOf(empty, missing, variable, empty)).hasValues)
    }

    @Test fun missingAndVariableValuesNeverShowAFalseDirectionOrSpeed() {
        val variable = WindsReading(WindsAloftRow(6000, temperatureC = 0, lightAndVariable = true))
        assertEquals("Light and variable", variable.wind)
        assertNull(variable.barb)
        assertEquals("0°C", variable.temperature)
        for (reading in listOf(WindsReading(null), WindsReading(WindsAloftRow(3000, hasWind = false)))) {
            assertEquals("—", reading.wind)
            assertEquals("—", reading.speed)
            assertEquals("—", reading.temperature)
            assertNull(reading.barb)
        }
        val wind = WindsReading(WindsAloftRow(39000, 7, 109, -52))
        assertEquals("007° 109 kt", wind.wind)
        assertEquals(7, wind.barb?.degrees)
        assertEquals("−52°C", wind.temperature)
    }

    @Test fun barbsRoundToFiveKnotsAndRetainAllFiftyKnotPennants() {
        for (speed in 5..250) {
            val barb = WindBarb(360, speed)
            val displayed = barb.pennants * 50 + barb.fullBarbs * 10 + if (barb.halfBarb) 5 else 0
            assertTrue(displayed in speed - 2..speed + 2)
            assertTrue(barb.fullBarbs in 0..4)
            assertEquals(speed, barb.knots)
        }
        val strong = WindBarb(298, 83)
        assertEquals(1, strong.pennants)
        assertEquals(3, strong.fullBarbs)
        assertTrue(strong.halfBarb)
        assertEquals(2, WindBarb(320, 98).pennants)
    }
}
