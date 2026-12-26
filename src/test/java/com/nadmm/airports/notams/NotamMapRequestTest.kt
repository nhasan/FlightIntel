/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotamMapRequestTest {
    private val live = Instant.parse("2026-12-26T16:00:00Z")
    private val target = NotamTarget(
        "SJC", "Mineta San Jose Intl", zone = ZoneId.of("America/Los_Angeles"),
        airport = NotamPosition(37.36, -121.93),
    )

    private fun obstacle() = Notam().apply {
        classification = "DOM"
        notamID = "12/049"
        location = "SJC"
        text = "OBST TOWER LGT 372700N1215900W (6.0NM N SJC) 1049FT (1001FT AGL) U/S"
        effectiveStart = OffsetDateTime.parse("2026-12-26T12:00Z")
        effectiveEnd = OffsetDateTime.parse("2026-12-27T23:30Z")
        schedule = "DLY 1800-2100"
        xovernotamID = "A0049/26"
        traffic = "IV"
        minimumFL = 0
        maximumFL = 11
        icaoText = "A0049/26 NOTAMN\nQ) KZOA/QOLAS/IV/M/AE/000/011/3727N12159W002"
    }

    private fun NotamMapRequest.restored(): NotamMapRequest {
        val buffer = ByteArrayOutputStream()
        ObjectOutputStream(buffer).use { it.writeObject(this) }
        return ObjectInputStream(ByteArrayInputStream(buffer.toByteArray())).use { it.readObject() as NotamMapRequest }
    }

    @Test
    fun mapKeepsTheSelectedNoticeAndPreviewAndDoesNotCountAsAnotherVisit() = runBlocking {
        val noMap = Notam().apply {
            classification = "DOM"
            notamID = "12/050"
            text = "RWY 12R CLSD"
        }
        var saves = 0
        val visit = NotamVisit(setOf("DOM:12/049\told")) { saves++ }
        val result = NotamResult.Loaded(listOf(noMap, obstacle()), live)
        val state = result.forVisit(target, visit)
        val [runway, tower] = state.items
        val preview = live.plusSeconds(3 * 3600)
        assertNull(state.mapRequest(runway, preview))
        val request = requireNotNull(state.mapRequest(tower, preview)).restored()
        assertEquals(target.airport, request.target.airport)
        assertEquals(target.label, request.target.label)
        assertEquals(target.zone, request.target.displayZone(local = true))
        assertNull(request.target.displayZone(local = false))
        assertEquals(NotamChange.MODIFIED, request.change)
        assertEquals(preview, request.preview)
        assertNull(request.savedAt)
        val item = requireNotNull(request.item())
        assertEquals(tower.number, item.number)
        assertEquals(tower.shapes, item.shapes)
        assertEquals(1049 to 1001, NotamGeometry.obstacleHeights(item.text))
        assertEquals(tower.icaoText, item.icaoText)
        assertEquals(NotamDisplay.qLineDetails(tower), NotamDisplay.qLineDetails(item))
        assertFalse(NotamDisplay.activeNow(item, live))
        assertEquals("Active for 2 h", NotamDisplay.status(item, preview))
        assertEquals("Ends in 1 d 4 h", NotamDisplay.expirationLabel(item, preview))
        assertEquals(
            NotamDisplay.asText(tower, target.location, target.zone, preview),
            NotamDisplay.asText(item, request.target.location, request.target.zone, preview),
        )
        assertEquals(1, saves)
    }

    @Test
    fun savedFeedKeepsTheNavaidFilterAndDoesNotAdvanceHistory() = runBlocking {
        val vor = NotamTarget("SJC", "San Jose", "VOR/DME")
        val radio = obstacle().apply {
            notamID = "12/051"
            text = "NAV VOR NOT MNT 372700N1215900W"
            selectionCode = "QNVXX"
        }
        val result = NotamResult.Loaded(listOf(obstacle(), radio), live, error = "Offline")
        val state = result.forVisit(vor, NotamVisit(emptySet()) { error("Unexpected history write") })
        val request = requireNotNull(state.mapRequest(state.items.single(), null)).restored()
        assertNull(request.preview)
        assertEquals(live, request.savedAt)
        assertEquals("Saved · 3 min ago", NotamDisplay.subtitle("Saved", request.savedAt, live.plusSeconds(180)))
        assertEquals("San Jose VOR/DME", request.target.label)
        assertEquals(NotamSubject.NAVAIDS, request.item()?.subject)
        assertEquals("12/051", request.item()?.number)
        assertEquals("Offline", state.error)
        assertEquals(live, state.fetchedAt)
    }

    @Test
    fun liveSheetCannotCallAnEndedNoticeActiveEvenWithAnUnknownSchedule() {
        val item = requireNotNull(NotamMapRequest(target, obstacle(), null, null).item())
        val end = requireNotNull(item.end)
        val unknown = item.copy(schedule = "EXC HOL", activity = null)
        assertTrue(NotamDisplay.current(listOf(item), end).isEmpty())
        assertFalse(NotamDisplay.activeNow(unknown, end))
        assertEquals("Check schedule", NotamDisplay.status(unknown, end.minusSeconds(1)))
        assertEquals("Expired", NotamDisplay.status(unknown, end))
        assertEquals("Expired", NotamDisplay.status(item, end))
        assertEquals("Est. end passed", NotamDisplay.status(item.copy(estimatedEnd = true), end))
        assertNull(NotamDisplay.expirationLabel(item, end))
    }
}
