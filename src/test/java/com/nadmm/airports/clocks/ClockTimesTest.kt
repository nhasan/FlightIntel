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

package com.nadmm.airports.clocks

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClockTimesTest {
    private val newYork = ZoneId.of("America/New_York")
    private val midnight = Instant.parse("2026-01-01T00:00:00Z")

    @Test fun datesAndLabelsFollowEachZoneAndPreferredOrder() {
        val prefs = ClockPreferences(home = homeZone("KDEN", "America/Denver"))
        val readings = prefs.readings(midnight, newYork)
        assertEquals(ClockReading("Local", "EST", "19:00:00", "Wed, 31 Dec 2025"), readings[0])
        assertEquals(ClockReading("UTC", "UTC", "00:00:00", "Thu, 1 Jan 2026"), readings[1])
        assertEquals(ClockReading("Home · KDEN", "MST", "17:00:00", "Wed, 31 Dec 2025"), readings[2])
        assertEquals(
            listOf(readings[1], readings[0], readings[2]),
            prefs.copy(localFirst = false).readings(midnight, newYork),
        )
    }

    @Test fun combineEquivalentHomeZoneOnly() {
        val shared = ClockPreferences(home = homeZone("KTTN", "US/Eastern"))
        assertEquals(listOf("Local · Home KTTN", "UTC"), shared.readings(midnight, newYork).map { it.label })
        // Phoenix and Denver share a winter offset but not their year-round rules.
        val different = ClockPreferences(home = homeZone("PHX", "America/Phoenix"))
        val clocks = different.readings(midnight, ZoneId.of("America/Denver"))
        assertEquals(3, clocks.size)
        assertEquals(clocks[0].time, clocks[2].time)
        assertEquals("Home · PHX", clocks[2].label)
    }

    @Test fun badOrMissingHomeNeverChangesLocalAndUtc() {
        for (id in listOf(null, "", " ", "Not/A/Zone")) assertNull(homeZone("TEST", id))
        assertNull(homeZone("", "America/New_York"))
        assertEquals(listOf("Local", "UTC"), ClockPreferences().readings(midnight, ZoneId.of("UTC")).map { it.label })
    }

    @Test fun countdownEndUsesZoneAtCompletionAcrossDaylightSavingChange() {
        val before = Instant.parse("2026-03-08T06:59:59Z")
        assertEquals("01:59:59 EST", endTime(before, true, newYork))
        assertEquals("03:00:00 EDT", endTime(before.plusSeconds(1), true, newYork))
        assertEquals("07:00:00 UTC", endTime(before.plusSeconds(1), false, newYork))
    }
}
