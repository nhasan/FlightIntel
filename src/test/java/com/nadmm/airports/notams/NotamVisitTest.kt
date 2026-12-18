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

package com.nadmm.airports.notams

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime
import java.time.ZoneOffset

class NotamVisitTest {
    private val key = "DOM:12/025"
    private val start = OffsetDateTime.parse("2026-12-09T12:00Z")

    private fun notice() = Notam().apply {
        classification = "DOM"
        notamID = "12/025"
        text = "RWY 06/24 CLSD"
        effectiveStart = start
        effectiveEnd = start.plusDays(2)
        schedule = "DLY 1200-1500"
    }

    @Test
    fun refreshKeepsBadgesUntilNextVisit() {
        var saved: Set<String>? = null
        fun open() = NotamVisit(saved) { saved = it }
        val original = mapOf(key to notice().fingerprint())
        assertTrue(open().compare(original, successful = true).isEmpty())
        val next = open()
        val changed = mapOf(
            key to notice().apply { effectiveEnd = start.plusDays(3) }.fingerprint(),
            "DOM:12/026" to notice().fingerprint(),
        )
        val expected = mapOf(key to NotamChange.MODIFIED, "DOM:12/026" to NotamChange.NEW)
        assertEquals(expected, next.compare(changed, successful = true))
        assertEquals(expected, next.compare(changed, successful = true))
        assertTrue(open().compare(changed, successful = true).isEmpty())
    }

    @Test
    fun upgradePreservesSeenIdsAndLearnsTheirContent() {
        val visit = NotamVisit(setOf(key)) {}
        val current = mapOf(key to "first", "FDC:6/1234" to "other")
        val added = mapOf("FDC:6/1234" to NotamChange.NEW)
        assertEquals(added, visit.compare(current, successful = true))
        val refreshed = current + (key to "second")
        assertEquals(added + (key to NotamChange.MODIFIED), visit.compare(refreshed, successful = true))
    }

    @Test
    fun failedRefreshDoesNotReplaceHistory() {
        var saved: Set<String>? = null
        fun open() = NotamVisit(saved) { saved = it }
        val visit = open()
        val current = mapOf(key to "current")
        val stale = mapOf(key to "stale")
        assertTrue(visit.compare(stale, successful = false).isEmpty())
        assertTrue(visit.compare(current, successful = true).isEmpty())
        assertEquals(mapOf(key to NotamChange.MODIFIED), visit.compare(stale, successful = false))
        assertTrue(open().compare(current, successful = true).isEmpty())
    }

    @Test
    fun emptyVisitIsDifferentFromNoHistory() {
        val visit = NotamVisit(null) {}
        assertTrue(visit.compare(emptyMap(), successful = true).isEmpty())
        assertEquals(mapOf(key to NotamChange.NEW), visit.compare(mapOf(key to "a"), successful = true))
    }

    @Test
    fun ignoresFeedTimestampsTimeZoneAndFormatting() {
        val equivalent = notice().apply {
            issued = start
            lastUpdated = start.plusHours(4)
            effectiveStart = start.withOffsetSameInstant(ZoneOffset.ofHours(-5))
            text = " RWY  06/24\nCLSD "
            schedule = "DLY   1200-1500"
            estimatedEnd = "N"
        }
        assertEquals(notice().fingerprint(), equivalent.fingerprint())
    }

    @Test
    fun detectsChangesToContentTimingAndLimits() {
        val before = notice().fingerprint()
        fun changed(edit: Notam.() -> Unit) = assertNotEquals(before, notice().apply(edit).fingerprint())
        changed { text = "RWY 06/24 CLSD EXC XNG" }
        changed { icaoText = "E) RWY 06/24 CLSD" }
        changed { effectiveStart = start.plusHours(1) }
        changed { effectiveEnd = start.plusHours(6) }
        changed { effectiveEnd = null }
        changed { estimatedEnd = "Y" }
        changed { schedule = "DLY 1200-1600" }
        changed { minimumFL = 20 }
        changed { maximumFL = 50 }
        changed { radius = 10 }
        changed { coordinates = "4042N07400W" }
        changed { traffic = "I" }
    }
}
