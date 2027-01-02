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
import com.nadmm.airports.ui.navigation.DrawerDestination
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TfrNavigationTest {
    private val overview = TfrRoute.Overview
    private val details = TfrRoute.Details("6/1001")

    private fun restore(vararg pages: TfrRoute): NavBackStack<TfrRoute> {
        val stack = NavBackStack<TfrRoute>(overview)
        for (page in pages) assertTrue(stack.openFrom(stack.last(), page))
        val serializer = NavBackStackSerializer<TfrRoute>()
        return Json.decodeFromString(serializer, Json.encodeToString(serializer, stack)).also {
            assertEquals(stack.toList(), it.toList())
        }
    }

    @Test fun restoredStackAllowsOneDetailAtATimeAndNeverPopsTheOverview() {
        val stack = restore(details)
        assertFalse(stack.openFrom(overview, TfrRoute.Details("6/1002")))
        assertFalse(stack.openFrom(details, TfrRoute.Details("6/1002")))
        stack.popPage()
        stack.popPage()
        assertFalse(stack.openFrom(overview, TfrRoute.Details(" ")))
        assertFalse(stack.openFrom(overview, overview))
        assertEquals(overview, stack.single())
    }

    @Test fun sharedPagesAreTemporaryAndOnlyOpenFromTheNationwideOverview() {
        val pages = DrawerDestination.entries.mapNotNull(tfrDrawer::route)
        assertEquals(listOf(TfrRoute.Settings, TfrRoute.Downloads, TfrRoute.About), pages)
        for (page in pages) {
            val stack = restore(page)
            assertFalse(stack.openFrom(overview, page))
            assertFalse(stack.openFrom(page, page))
            assertFalse(stack.openFrom(page, details))
            assertFalse(restore(details).openFrom(details, page))
            stack.popPage()
            assertEquals(overview, stack.single())
            assertTrue(stack.openFrom(overview, details))
        }
    }

    @Test fun homeAirportPickerRestoresAboveSettingsWithoutOpeningANotice() {
        val picker = TfrRoute.ChooseHomeAirport
        val settings = TfrRoute.Settings
        val stack = restore(settings, picker)
        assertFalse(stack.openFrom(settings, picker))
        assertFalse(stack.openFrom(picker, details))
        stack.popPage()
        assertEquals(settings, stack.last())
        stack.popPage()
        assertFalse(stack.openFrom(overview, picker))
        assertFalse(stack.openFrom(settings, picker))
        assertEquals(overview, stack.single())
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

    @Test fun detailSectionsRestoreIndependentlyWhenTextMovesBetweenAPaneAndATab() {
        val initial = TfrDetailSections()
        assertTrue(initial.information && initial.operating)
        assertFalse(initial.originalOpen)
        assertTrue(initial.boundaries.isEmpty())
        val expanded = initial.copy(operating = false, originalOpen = true).toggleBoundary(1).toggleBoundary(3)
        val restored = Json.decodeFromString<TfrDetailSections>(Json.encodeToString(expanded))
        assertEquals(expanded, restored)
        assertEquals(setOf(3), restored.toggleBoundary(1).boundaries)
        assertEquals(expanded.copy(boundaries = emptySet()), restored.toggleBoundary(3).toggleBoundary(1))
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
