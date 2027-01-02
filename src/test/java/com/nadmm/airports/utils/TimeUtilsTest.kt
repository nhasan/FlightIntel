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

package com.nadmm.airports.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class TimeUtilsTest {
    private val eastern = ZoneId.of("America/New_York")

    // Supply the localized part on the JVM. Android ICU handles it on the device.
    private fun display(from: String, to: String = from, zone: ZoneId = eastern, currentYear: Int? = null) =
        TimeUtils.formatInterval(
            Instant.parse(from).toEpochMilli(), Instant.parse(to).toEpochMilli(), zone, Locale.US, currentYear,
        ) { skeleton, start, end ->
            val pattern = when (skeleton) {
                "MMMdHm" -> "MMM d, HH:mm"
                "yMMMdHm" -> "MMM d, yyyy, HH:mm"
                "Hm" -> "HH:mm"
                else -> error("Unexpected date skeleton $skeleton")
            }
            val formatter = DateTimeFormatter.ofPattern(pattern, Locale.US).withZone(zone)
            val first = formatter.format(Instant.ofEpochMilli(start))
            if (start == end) first else "$first – ${formatter.format(Instant.ofEpochMilli(end))}"
        }

    @Test fun zoneNamesFollowTheReportedInstantAndSelectedZone() {
        assertEquals("Jan 4, 07:00 EST", display("2027-01-04T12:00:00Z"))
        val summer = "2027-07-04T12:00:00Z"
        assertEquals("Jul 4, 08:00 EDT", display(summer))
        assertEquals("Jul 4, 05:00 PDT", display(summer, zone = ZoneId.of("America/Los_Angeles")))
        assertEquals("Jul 4, 12:00 UTC", display(summer, zone = ZoneId.of("UTC")))
    }

    @Test fun repeatedWallTimeKeepsBothInstants() {
        assertEquals("Nov 7, 01:30 EDT – 01:30 EST", display("2027-11-07T05:30:00Z", "2027-11-07T06:30:00Z"))
    }

    @Test fun springTransitionShowsBothOffsetsEvenAcrossMidnight() {
        val end = "2027-03-14T07:30:00Z"
        assertEquals("Mar 14, 01:30 EST – 03:30 EDT", display("2027-03-14T06:30:00Z", end))
        assertEquals("Mar 13, 23:30 EST – Mar 14, 03:30 EDT", display("2027-03-14T04:30:00Z", end))
    }

    @Test fun unchangedOffsetUsesOneIntervalAndOneZone() {
        assertEquals("Jul 4, 23:30 – Jul 5, 01:30 EDT", display("2027-07-05T03:30:00Z", "2027-07-05T05:30:00Z"))
    }

    @Test fun yearsFollowTheDisplayedDateAtMidnight() {
        val from = "2027-01-01T04:30:00Z"
        assertEquals("Dec 31, 23:30 EST", display(from))
        assertEquals("Dec 31, 23:30 EST", display(from, currentYear = 2026))
        assertEquals("Dec 31, 2026, 23:30 EST", display(from, currentYear = 2027))
        assertEquals("Dec 31, 2026, 23:30 – Jan 1, 2027, 00:30 EST", display(from, "2027-01-01T05:30:00Z"))
    }
}
