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

package com.nadmm.airports.afd.communications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceHoursTest {
    private fun seasons(hours: String) = ServiceHours("Control tower", hours).seasons

    @Test fun bethelKeepsBothSeasonsInPublishedOrder() {
        val source = "0700-2200 1 APR - 31 OCT; 0700-2000 1 NOV - 31 MAR."
        val hours = ServiceHours("Control tower", source)
        assertEquals(source, hours.published)
        assertEquals(
            listOf(SeasonHours("1 Apr – 31 Oct", "07:00–22:00"), SeasonHours("1 Nov – 31 Mar", "07:00–20:00")),
            hours.seasons,
        )
    }

    @Test fun dateFirstSchedulesCanMixDayAndMonthOrder() {
        val juneau = seasons("1 APR - SEP 30 0600 - 2300,  1 OCT - MAR 31, 0700 - 2000.")
        assertEquals(SeasonHours("1 Apr – 30 Sep", "06:00–23:00"), juneau.first())
        assertEquals(SeasonHours("1 Oct – 31 Mar", "07:00–20:00"), juneau.last())
        val grandCanyon = seasons("JUN 1 - SEP 30 - 0600-2000,  OCT 1 - MAY 31 0700-1900")
        assertEquals(SeasonHours("1 Jun – 30 Sep", "06:00–20:00"), grandCanyon.first())
        assertEquals(SeasonHours("1 Oct – 31 May", "07:00–19:00"), grandCanyon.last())
    }

    @Test fun truckeeKeepsAllFourSeasonsAndTheSeptemberRange() {
        val hours = seasons("MAR 15-APR 30 0700-1930; MAY 1-AUG 31 0700-2000; SEP 1-30 0700-1900; OCT 1-MAR 14 0700-1800.")
        assertEquals(
            listOf(
                SeasonHours("15 Mar – 30 Apr", "07:00–19:30"),
                SeasonHours("1 May – 31 Aug", "07:00–20:00"),
                SeasonHours("1–30 Sep", "07:00–19:00"),
                SeasonHours("1 Oct – 14 Mar", "07:00–18:00"),
            ),
            hours,
        )
    }

    @Test fun monthOnlyRangesAndOvernightPeriodsRetainTheirPrecision() {
        val maui = seasons("0600-2300 (MAR-NOV) 0600-2400 (NOV-MAR)")
        assertEquals(SeasonHours("Mar – Nov", "06:00–23:00"), maui.first())
        assertEquals(SeasonHours("Nov – Mar", "06:00–24:00"), maui.last())
        val fortMyers = seasons("0530-0100 1 NOV-30 APR; 0600-0000 1 MAY-31 OCT")
        assertEquals(SeasonHours("1 Nov – 30 Apr", "05:30–01:00"), fortMyers.first())
        assertEquals(SeasonHours("1 May – 31 Oct", "06:00–00:00"), fortMyers.last())
    }

    @Test fun seasonsCanUseWeekdayRulesOrNameTheTimeBasisWithoutCalendarDates() {
        val flyingCloud = seasons("0600-2100, 1ST SUN IN NOV-2ND SAT IN MAR; 0600-2200, 2ND SUN IN MAR-1ST SAT IN NOV.")
        assertEquals(SeasonHours("1st Sun in Nov – 2nd Sat in Mar", "06:00–21:00"), flyingCloud.first())
        assertEquals(SeasonHours("2nd Sun in Mar – 1st Sat in Nov", "06:00–22:00"), flyingCloud.last())
        assertEquals(
            listOf(SeasonHours("EST", "07:00–21:00"), SeasonHours("EDT", "07:00–22:00")),
            seasons("0700 - 2100  EST; 0700 - 2200  EDT"),
        )
        assertEquals(
            listOf(SeasonHours("Daylight time", "07:00–21:00"), SeasonHours("Standard time", "08:00–18:00")),
            seasons("0700-2100 DALGT TIME; 0800-1800 STANDARD TIME"),
        )
    }

    @Test fun otherHoursAndIncompleteOrQualifiedSchedulesKeepThePublishedText() {
        assertEquals("24 hours", ServiceHours("ATIS", "24").display)
        for (text in listOf(
            "0600-2200", "SAME AS TWR", "1100-0400Z++", "0700-2100 MON-FRI; 0800-1700 SAT & SUN",
            "0700-2200 1 APR - 31 OCT; CLSD HOL.", "0700-2200 1 APR-31 OCT; 0700-2000 1 NOV-31 FEB",
            "0700-2260 1 APR-31 OCT; 0700-2000 1 NOV-31 MAR", "0700-2200 APR-OCT; 0600-1700Z++ NOV-MAR",
            "0700-2200 APR-OCT; 0600-1700 NOV-MAR EXC HOL",
        )) {
            val hours = ServiceHours("Control tower", text)
            assertTrue(text, hours.seasons.isEmpty())
            assertEquals(text, hours.display)
        }
    }
}
