/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrShape
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TfrNavigationTest {
    @Test fun restoredStackAllowsOneDetailAtATimeAndNeverPopsTheOverview() {
        val stack = NavBackStack<TfrRoute>(TfrRoute.Overview)
        stack.openNotice(null)
        stack.openNotice(" ")
        stack.openNotice("6/1001")
        stack.openNotice("6/1002")
        val serializer = NavBackStackSerializer<TfrRoute>()
        val restored = Json.decodeFromString(serializer, Json.encodeToString(serializer, stack))
        assertEquals(listOf(TfrRoute.Overview, TfrRoute.Details("6/1001")), restored.toList())
        restored.closeNotice()
        restored.closeNotice()
        assertEquals(TfrRoute.Overview, restored.single())
    }

    @Test fun lookupRemainsIndependentOfFilteredRowsAndRejectsAWithdrawnOrAmbiguousId() {
        val tfr = notice("1", expires = 100)
        val results = TfrResults(listOf(tfr))
        assertTrue(results.rowsAt(200).isEmpty())
        assertSame(tfr, results.notice("1"))
        assertNull(results.notice("other"))
        assertNull(TfrResults(emptyList()).notice("1"))
        assertNull(TfrResults(listOf(tfr, notice("1"))).notice("1"))
    }

    @Test fun overlapRestoresTheExactSelectedPageAndShapesAfterReorderingTheFeed() {
        val initial = listOf(notice("2"), notice("1"))
        val pick = TfrPick(initial.map { TfrHit(TfrRow(it), listOf(it.shapes.last())) }).apply { page = 1 }
        val encoded = Json.encodeToString(pick.save())
        assertFalse(encoded.contains("latitudes"))
        assertFalse(encoded.contains("Original body"))
        val rows = listOf(TfrRow(notice("1")), TfrRow(notice("2")))
        val restored = checkNotNull(Json.decodeFromString<TfrSavedPick>(encoded).resolve(rows, 100))
        assertEquals(1, restored.page)
        assertSame(rows.first(), restored.current.row)
        assertSame(rows.first().shapes.last(), restored.current.shapes.single())
        assertSame(rows.last(), restored.matches.first().row)
        assertTrue(restored.validAt(rows, 100))
    }

    @Test fun changedExpiredOrFilteredAreasCannotReopenAnOldSheet() {
        val row = TfrRow(notice("1"))
        val saved = TfrPick(listOf(TfrHit(row, row.shapes))).save()
        assertNull(saved.resolve(emptyList(), 100))
        assertNull(saved.resolve(listOf(TfrRow(notice("1").apply { reason = "Changed" })), 100))
        assertNull(saved.resolve(listOf(row), 500))
        assertNull(saved.copy(page = 1).resolve(listOf(row), 100))
        assertNull(saved.copy(hits = listOf(saved.hits.single().copy(shapes = listOf(7)))).resolve(listOf(row), 100))
        val near = NearbyTfr(row.tfr, row.shapes.drop(1), 1.0, 90.0, TfrOrigin.AIRPORT)
        assertNull(saved.resolve(listOf(row.copy(nearby = near)), 100))
    }

    @Test fun mapSelectionDoesNotChangeWholeNoticeStatus() {
        val row = TfrRow(notice("1"))
        val point = TfrHit(row, listOf(row.shapes.last()))
        assertTrue(point.isPartial)
        assertFalse(TfrHit(row, row.shapes).isPartial)
        assertEquals(TfrStatus.UPCOMING, point.timingAt(100).status)
        assertEquals(TfrStatus.ACTIVE, TfrDetailContent(row.tfr).schedules.timingAt(100).status)
        assertEquals(listOf(row.tfr.areas.last()), point.shapes.linkedAreas())
    }

    @Test fun wholeNoticeIncludesUnmappedTimesEvenWhenAllOutlinesOverlap() {
        val notice = notice("1").apply {
            unmappedWindows += TfrList.TfrWindow(-100, 0, null, null, false, emptyList())
            activeTime = -100
        }
        val point = TfrHit(TfrRow(notice), notice.shapes)
        assertTrue(point.isPartial)
        assertEquals(TfrStatus.UPCOMING, point.timingAt(-50).status)
        assertEquals(TfrStatus.ACTIVE, notice.statusAt(-50))
    }

    @Test fun targetsFollowSectionsWhenRestrictionsInformationOrGeometryAreAbsent() {
        val minimal = TfrDetailContent(Tfr())
        assertEquals(1, minimal.originalIndex(false))
        assertEquals(2, minimal.originalIndex(true))
        val tfr = notice("1")
        val first = TfrDetailContent(tfr)
        assertEquals(1, first.areaHeading)
        assertEquals(2, first.firstArea)
        assertEquals(4, first.originalIndex(false))
        val full = TfrDetailContent(notice("2").apply { restriction = "Remain clear" })
        assertEquals(2, full.areaHeading)
        assertEquals(3, full.firstArea)
        assertEquals(5, full.originalIndex(false))
        assertEquals(6, full.originalIndex(true))
    }

    @Test fun hitTestOffersAllLinkedAreasOnceAndPrefersDirectHits() {
        val tfr = notice("1")
        val first = tfr.areas.first()
        val second = tfr.areas.last()
        fun outline(area: TfrArea?, left: Float) = TfrFootprint(TfrRow(tfr), shape(area, 0, 500)).apply {
            floatArrayOf(left, left + 20, left + 20, left).copyInto(x)
            floatArrayOf(0f, 0f, 20f, 20f).copyInto(y)
            updateBounds(500f)
        }
        val rows = listOf(outline(first, 0f), outline(first, 2f), outline(second, 10f))
        assertEquals(listOf(first), rows.areasAt(8f, 10f, 5f))
        assertEquals(listOf(first, second), rows.areasAt(15f, 10f, 5f))
        assertEquals(listOf(second), rows.areasAt(31f, 10f, 5f))
        assertTrue(rows.areasAt(36f, 10f, 5f).isEmpty())
        assertTrue((rows + outline(null, 31f)).areasAt(32f, 10f, 5f).isEmpty())
    }

    private fun notice(id: String, expires: Long = 500L) = Tfr().apply {
        notamId = id
        text = "Original body"
        activeTime = 0
        expireTime = expires
        for (i in 0..1) {
            val from = i * 200L
            val area = TfrArea("Same published name", null, null, from, expires, null, null,
                arrayListOf(), noticeIndex = i)
            areas += area
            shapes += shape(area, from, expires)
        }
    }

    private fun shape(area: TfrArea?, from: Long, until: Long) = TfrShape(
        doubleArrayOf(40.0, 40.0, 40.1, 40.1), doubleArrayOf(-75.0, -74.9, -74.9, -75.0),
        activeTime = from, expireTime = until, area = area,
    )
}
