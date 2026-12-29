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

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NotamNavigationTest {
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

    @Test fun restoredStackHoldsOnlyOneNoticeKeyAndCannotPopTheList() {
        val stack = NavBackStack<NotamRoute>(NotamRoute.List)
        stack.openMap(null)
        stack.openMap(" ")
        stack.openMap("DOM:12/049")
        stack.openMap("FDC:12/050")
        val serializer = NavBackStackSerializer<NotamRoute>()
        val encoded = Json.encodeToString(serializer, stack)
        val restored = Json.decodeFromString(serializer, encoded)
        assertEquals(listOf(NotamRoute.List, NotamRoute.Map("DOM:12/049")), restored.toList())
        restored.closeMap()
        restored.closeMap()
        assertEquals(NotamRoute.List, restored.single())
    }

    @Test fun cardTogglesAreIndependentPerNoticeAndOnlyNonDefaultsAreSaved() {
        val state = mutableStateOf<Map<String, NotamOptions>>(emptyMap())
        val cards = NotamCards(state)
        cards["one"] = NotamOptions(raw = true, qLine = true)
        cards["two"] = NotamOptions(icao = true)
        val restored = NotamCards(mutableStateOf(Json.decodeFromString(Json.encodeToString(state.value))))
        assertEquals(NotamOptions(true, false, true), restored["one"])
        assertEquals(NotamOptions(false, true, false), restored["two"])
        cards["one"] = NotamOptions()
        assertEquals(setOf("two"), state.value.keys)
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
        assertNull(runway.mapKey)
        assertNull(state.mappedNotice(runway.key))
        assertEquals(target.airport, state.target.airport)
        assertEquals(target.label, state.target.label)
        assertEquals(target.zone, state.target.displayZone(local = true))
        assertNull(state.target.displayZone(local = false))
        assertEquals(NotamChange.MODIFIED, state.changes[tower.key])
        assertNull(state.savedAt)
        val item = requireNotNull(state.mappedNotice(checkNotNull(tower.mapKey)))
        assertSame(tower, item)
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
            NotamDisplay.asText(item, state.target.location, state.target.zone, preview),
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
        val item = requireNotNull(state.mappedNotice("DOM:12/051"))
        assertNull(state.mappedNotice("DOM:12/049"))
        assertEquals(live, state.savedAt)
        assertEquals("Saved · 3 min ago", NotamDisplay.subtitle("Saved", state.savedAt, live.plusSeconds(180)))
        assertEquals("San Jose VOR/DME", state.target.label)
        assertEquals(NotamSubject.NAVAIDS, item.subject)
        assertEquals("12/051", item.number)
        assertEquals("Offline", state.error)
        assertEquals(live, state.fetchedAt)
    }

    @Test
    fun liveSheetCannotCallAnEndedNoticeActiveEvenWithAnUnknownSchedule() {
        val item = requireNotNull(target.item(obstacle()))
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

    @Test fun missingAndDuplicateNumbersKeepTheirTextWithoutAmbiguousLinksOrVisitBadges() = runBlocking {
        val notices = listOf(obstacle(), obstacle(), obstacle().apply { notamID = null },
            obstacle().apply { classification = " " }, obstacle().apply { classification = "FDC" })
        val feed = NotamResult.Loaded(notices, live).forVisit(target, NotamVisit(emptySet()) {})
        assertEquals(5, feed.items.map { it.key }.distinct().size)
        assertEquals(notices.map { it.text }, feed.items.map { it.text })
        assertTrue(feed.items.take(4).all { !it.identified && it.mapKey == null })
        assertNull(feed.mappedNotice("DOM:12/049"))
        assertEquals("FDC 12/049", feed.mappedNotice("FDC:12/049")?.number)
        assertEquals(mapOf("FDC:12/049" to NotamChange.NEW), feed.changes)
    }

    @Test fun restoredComparisonKeepsChangesDoesNotWriteHistoryAndResolvesTheCurrentVersion() = runBlocking {
        val visit = NotamVisit(setOf("DOM:12/049\told")) {}
        val first = NotamResult.Loaded(listOf(obstacle()), live).forVisit(target, visit)
        val restored = NotamVisit(checkNotNull(visit.baselineEntries()).toSet()) { error("Repeated visit") }
        val result = NotamResult.Loaded(listOf(obstacle().apply { text = text + " NEW" }), live)
        val feed = result.forVisit(target, restored, restored = true)
        assertEquals(first.changes, feed.changes)
        val original = first.items.single()
        assertTrue(original.version != feed.mappedNotice(original.key)?.version)
        assertNull(feed.mappedNotice("withdrawn"))
        assertNull(feed.copy(items = emptyList()).mappedNotice(original.key))
    }
}
