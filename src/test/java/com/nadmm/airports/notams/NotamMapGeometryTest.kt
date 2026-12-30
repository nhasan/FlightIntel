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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.GeoPoint

class NotamMapGeometryTest {
    private val screen = Size(400f, 400f)

    // Use ten pixels per degree to keep the test coordinates within geographic bounds.
    private fun path(vararg points: Pair<Int, Int>, closed: Boolean = true): NotamMapPath {
        val vertices = points.map { [x, y] -> GeoPoint(y / 10.0, x / 10.0) }
        return NotamMapPath(vertices, closed).apply { projectAt() }
    }

    private fun NotamMapPath.projectAt(dx: Float = 0f, world: Float = 1000f) {
        project(world, screen, 2f) { Offset((it.longitude * 10).toFloat() + dx, (it.latitude * 10).toFloat()) }
    }

    @Test fun circleFitsItsWholeGeographicPerimeterAndUsesItForTaps() {
        val center = NotamPosition(65.0, 179.99)
        val geometry = NotamMapGeometry(listOf(NotamShape.Circle(center, 6.5)))
        assertEquals(60, geometry.fit.size)
        val [west, east] = NotamGeometry.mapLongitudes(geometry.fit.map { it.longitude }, 2.0 / 60)
        assertTrue(west in 179.0..180.0)
        assertTrue(east in -180.0..-179.0)
        val origin = center.geoPoint()
        for (point in geometry.fit) {
            assertTrue(point.longitude in -180.0..180.0)
            assertEquals(6.5 * 1852, origin.distanceToAsDouble(point), .01)
        }
        val circle = geometry.paths.single()
        assertTrue(circle.closed)
        circle.project(360000f, screen, 2f) {
            Offset(
                200f + ((it.longitude - center.longitude) * 1000).toFloat(),
                200f + ((center.latitude - it.latitude) * 1000).toFloat(),
            )
        }
        assertTrue(circle.hit(Offset(200f, 200f), 24f))
        assertTrue(circle.hit(Offset(370f, 200f), 24f))
        assertFalse(circle.hit(Offset(200f, 320f), 24f))
        assertFalse(circle.hit(Offset(390f, 290f), 24f))
    }

    @Test fun incompleteShapesAndUnprojectedRoutesHaveNoTapTargets() {
        val vertices = listOf(NotamPosition(1.0, 1.0), NotamPosition(2.0, 2.0))
        val geometry = NotamMapGeometry(listOf(
            NotamShape.Area(vertices), NotamShape.Line(vertices.take(1)), NotamShape.Line(vertices),
        ))
        val route = geometry.paths.single()
        assertFalse(route.hit(Offset.Zero, 24f))
        route.projectAt()
        assertTrue(route.hit(Offset(15f, 15f), 24f))
    }

    @Test fun fitIncludesPointsAndOpenRoutesButShadedAreasDrawFirst() {
        val route = NotamShape.Line(listOf(NotamPosition(10.0, 10.0), NotamPosition(20.0, 20.0)))
        val area = NotamShape.Area(route.points + NotamPosition(40.0, 12.0))
        val point = NotamShape.Point(NotamPosition(30.0, 25.0))
        val geometry = NotamMapGeometry(listOf(route, point, area))
        assertEquals(listOf(true, false), geometry.paths.map { it.closed })
        assertEquals(6, geometry.fit.size)
        assertTrue(point.position.geoPoint() in geometry.fit)
        assertTrue(NotamMapGeometry(listOf(point)).paths.isEmpty())
    }

    @Test fun concaveAreaIncludesItsEdgesAndClosingSegmentButNotTheNotch() {
        val area = path(10 to 10, 90 to 10, 90 to 90, 50 to 50, 10 to 90)
        assertTrue(area.hit(Offset(50f, 20f), 24f))
        assertTrue(area.hit(Offset(70f, 70f), 24f))
        assertTrue(area.hit(Offset(90f, 90f), 24f))
        assertTrue(area.hit(Offset(10f, 35f), 24f))
        assertFalse(area.hit(Offset(50f, 51f), 24f))
        assertFalse(area.hit(Offset(9f, 35f), 24f))
    }

    @Test fun boundaryHitsDoNotDependOnRoundingAFractionOfTheEdgeLength() {
        val area = path(0 to 0, 13 to 0, 13 to 13, 0 to 13)
        assertTrue(area.hit(Offset(13f, 7f), 24f))
        assertTrue(area.hit(Offset(6f, 13f), 24f))
        assertFalse(area.hit(Offset(13.1f, 7f), 24f))
    }

    @Test fun evenOddFillLeavesADoublyTracedInteriorEmpty() {
        val area = path(
            10 to 10, 90 to 10, 90 to 90, 10 to 90, 10 to 10,
            30 to 30, 70 to 30, 70 to 70, 30 to 70, 30 to 30,
        )
        assertTrue(area.hit(Offset(80f, 50f), 24f))
        assertFalse(area.hit(Offset(50f, 50f), 24f))
    }

    @Test fun openRouteUsesDistanceToEachSegmentAndEndpointWithoutAClosingEdge() {
        val route = path(50 to 50, 250 to 50, 250 to 250, closed = false)
        val radius = NOTAM_TAP_RADIUS_DP * 2
        assertTrue(route.hit(Offset(150f, 98f), radius))
        assertFalse(route.hit(Offset(150f, 98.1f), radius))
        assertTrue(route.hit(Offset(202f, 160f), radius))
        assertTrue(route.hit(Offset(250f, 298f), radius))
        assertFalse(route.hit(Offset(290f, 290f), radius))
        assertFalse(route.hit(Offset(150f, 150f), radius))
    }

    @Test fun repeatedRouteCoordinatesDoNotPreventHittingTheNextSegment() {
        val a = 20 to 20
        val route = path(a, a, 180 to 180, closed = false)
        assertTrue(route.hit(Offset(20f, 20f), 24f))
        assertTrue(route.hit(Offset(100f, 130f), 24f))
        assertFalse(route.hit(Offset(100f, 140f), 24f))
    }

    @Test fun dateLineAreaAndRouteUseBothVisibleCopiesAndLeaveTheMiddleEmpty() {
        val a = 380 to 50
        val b = 20 to 50
        val area = path(a, b, 20 to 90, 380 to 90)
        val route = path(b, a, closed = false)
        for (shape in listOf(area, route)) {
            shape.projectAt(world = 400f)
            assertEquals(2, buildList { shape.forEachVisibleCopy { add(it) } }.size)
            assertTrue(shape.hit(Offset(5f, 60f), 24f))
            assertTrue(shape.hit(Offset(395f, 60f), 24f))
            assertFalse(shape.hit(Offset(200f, 60f), 24f))
        }
    }

    @Test fun panningReplacesOldTargetsAndSkipsOffscreenPaths() {
        val route = path(50 to 50, 70 to 80, closed = false)
        assertTrue(route.hit(Offset(50f, 50f), 24f))
        route.projectAt(dx = 100f)
        assertFalse(route.hit(Offset(50f, 50f), 24f))
        assertTrue(route.hit(Offset(150f, 50f), 24f))
        route.projectAt(dx = 360f)
        route.forEachVisibleCopy { error("Offscreen path") }
        assertFalse(route.hit(Offset(399f, 50f), 24f))
        route.projectAt()
        assertTrue(route.hit(Offset(50f, 50f), 24f))
    }

    @Test fun aSegmentCrossingTheViewportCanHaveBothEndpointsOffscreen() {
        val route = path(-20 to 60, 420 to 60, closed = false)
        assertTrue(route.hit(Offset(200f, 60f), 24f))
        route.project(1000f, screen, 2f) { Offset((it.longitude * 10).toFloat(), -10f) }
        route.forEachVisibleCopy { error("Route above the viewport") }
        assertFalse(route.hit(Offset(200f, 0f), 24f))
    }
}
