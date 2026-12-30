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

package com.nadmm.airports.tfr

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.ui.map.mayShowSegment
import com.nadmm.airports.ui.map.wrappedX
import com.nadmm.airports.utils.longitudeBounds
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.GeoPoint

class TfrOverviewTest {
    private fun shape(west: Double = 0.0, start: Long = 0, end: Long = 500, check: Boolean = false) =
        TfrShape(
            doubleArrayOf(0.0, 0.0, 1.0, 1.0), doubleArrayOf(west, west + 1, west + 1, west),
            activeTime = start, expireTime = end, invalidTimes = check,
        )

    private fun row(id: String, vararg areas: TfrShape) = TfrRow(Tfr().apply {
        notamId = id
        activeTime = 0
        expireTime = 500
        shapes.addAll(areas)
    })

    private fun TfrRow.footprints() = shapes.map { shape ->
        TfrFootprint(this, shape).apply {
            for (i in x.indices) {
                x[i] = shape.longitudes[i].toFloat() * 100
                y[i] = shape.latitudes[i].toFloat() * 100
            }
            updateBounds(1000f)
        }
    }

    @Test fun identicalOutlinesDrawOnceButEachOverlappingNoticeCanTakeFocus() {
        val active = row("1", shape(), shape())
        val later = row("2", shape(start = 200), shape(west = 2.0))
        val areas = later.footprints() + active.footprints()
        val hits = areas.matchesAt(50f, 50f, 12f, 100)
        assertEquals(listOf(active, later), hits.map { it.row })
        assertEquals(2, hits.first().shapes.size)

        val normal = areas.overviewOutlines(null, 100)
        assertEquals(2, normal.size)
        assertTrue(normal.all { it.status == TfrStatus.ACTIVE && !it.focused })
        assertSame(active, normal.single { it.area.left == 0f }.area.row)

        val paged = areas.overviewOutlines(hits.last(), 100)
        assertEquals(2, paged.size)
        assertSame(later.shapes[0], paged.last().area.shape)
        assertEquals(TfrStatus.UPCOMING, paged.last().status)
        assertTrue(paged.last().focused)
        assertFalse(paged.first().focused)
        assertSame(later.shapes[1], paged.first().area.shape)
    }

    @Test fun previewChangesTheWinningOutlineAtTheExactStartAndEnd() {
        val active = row("1", shape(end = 150))
        val future = row("2", shape(start = 200, end = 250))
        val areas = active.footprints() + future.footprints()
        val picked = areas.matchesAt(50f, 50f, 12f, 100).first()
        assertTrue(areas.overviewOutlines(picked, 149).single().focused)
        val upcoming = areas.overviewOutlines(picked, 150).single()
        assertFalse(upcoming.focused)
        assertEquals(TfrStatus.UPCOMING, upcoming.status)
        assertEquals(TfrStatus.ACTIVE, areas.overviewOutlines(null, 200).single().status)
        assertTrue(areas.overviewOutlines(null, 250).isEmpty())
        assertTrue(areas.matchesAt(50f, 50f, 12f, 250).isEmpty())
    }

    @Test fun uncertainOutlinesTakePriorityOverUpcomingAndDrawBelowActive() {
        val areas = row("1", shape(check = true), shape(start = 200), shape(west = 1.0), shape(2.0, 200))
            .footprints()
        assertEquals(
            listOf(TfrStatus.UPCOMING, TfrStatus.CHECK, TfrStatus.ACTIVE),
            areas.overviewOutlines(null, 100).map { it.status },
        )
    }

    @Test fun enclosedExclusionWithTheSameWindingIsOutsideTheTapTarget() {
        // Both squares run clockwise and the connecting edge is traced in both directions.
        val shape = TfrShape(
            doubleArrayOf(0.0, 0.0, 3.0, 3.0, 0.0, 1.0, 1.0, 2.0, 2.0, 1.0, 0.0),
            doubleArrayOf(0.0, 3.0, 3.0, 0.0, 0.0, 1.0, 2.0, 2.0, 1.0, 1.0, 0.0),
        )
        val areas = row("1", shape).footprints()
        assertTrue(areas.matchesAt(150f, 150f, 12f, 100).isEmpty())
        val hit = areas.matchesAt(250f, 150f, 12f, 100).single()
        assertTrue(areas.overviewOutlines(hit, 100).single().focused)
    }

    @Test fun dotAndHitShareTheWrappedCenterAndSwitchToAnAreaAtOneDiameter() {
        val area = row("1", shape()).footprints().single()
        floatArrayOf(998f, 5f, 5f, 998f).copyInto(area.x)
        floatArrayOf(2f, 2f, 4f, 4f).copyInto(area.y)
        area.updateBounds(1000f)
        assertTrue(area.useDot(4f))
        assertEquals(1001.5f, area.centerX)
        assertEquals(3f, area.centerY)
        assertTrue(area.onDot(area.centerX, 7f, 4f))
        assertFalse(area.onDot(area.centerX, 7.1f, 4f))
        area.x[1] = 6f
        area.updateBounds(1000f)
        assertFalse(area.useDot(4f))
        assertFalse(area.onDot(area.centerX, area.centerY, 4f))
    }

    @Test fun highZoomKeepsCrossingRingSegmentsAndSkipsOffscreenArcs() {
        val screen = Rect(-2f, -2f, 102f, 202f)
        assertTrue(screen.mayShowSegment(Offset(-20000f, 52f), Offset(20000f, 48f)))
        assertTrue(screen.mayShowSegment(Offset(50f, 20000f), Offset(60f, -20000f)))
        assertTrue(screen.mayShowSegment(Offset(10f, -1f), Offset(50f, -2f)))
        assertFalse(screen.mayShowSegment(Offset(103f, 0f), Offset(1000f, 200f)))
        assertFalse(screen.mayShowSegment(Offset(-20000f, -3f), Offset(20000f, -500f)))
    }

    @Test fun nearbyRingStaysCenteredAtFiftyNauticalMilesAcrossTheDateLine() {
        for (longitude in listOf(179.9, -179.9)) {
            val ring = GeoPoint(51.0, longitude).tfrRadiusRing()
            assertEquals(121, ring.size)
            assertEquals(ring.first().latitude, ring.last().latitude, 1e-8)
            assertEquals(ring.first().longitude, ring.last().longitude, 1e-8)
            val [west, east] = longitudeBounds(ring.map { it.longitude })
            assertTrue(west > 0 && east < 0)

            // Check the drawn ring against the same spherical distance used by the nearby list.
            val search = TfrSearch(51.0, longitude)
            for (point in ring) {
                val x = wrappedX(point.longitude.toFloat(), longitude.toFloat(), 360f)
                assertTrue(abs(x - longitude) < 1.5)
                val shape = TfrShape(doubleArrayOf(point.latitude), doubleArrayOf(point.longitude))
                val match = search.nearby(listOf(row("1", shape).tfr), 100).single()
                assertEquals(50.0, match.distanceNm, 1e-8)
            }
        }
    }
}
