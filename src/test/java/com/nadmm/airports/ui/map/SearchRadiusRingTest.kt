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

package com.nadmm.airports.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.GeoPoint

class SearchRadiusRingTest {
    @Test fun eachConfiguredRadiusFitsTheSameClosedPerimeterThatIsDrawn() {
        for (radius in listOf(10, 30, 50)) {
            val area = FacilitySearchArea(MapOrigin(40.28, -74.81, radius))
            val points = area.ring
            assertEquals(121, points.size)
            assertEquals(points.first().latitude, points.last().latitude, 1e-9)
            assertEquals(points.first().longitude, points.last().longitude, 1e-9)
            val box = requireNotNull(mapBounds(points))
            assertEquals(points.first().latitude, box.latNorth, 1e-9)
            assertEquals(points[60].latitude, box.latSouth, 1e-9)
            assertTrue(area.center.latitude in box.latSouth..box.latNorth)
            assertTrue(area.center.longitude in box.lonWest..box.lonEast)
            for (point in points) {
                assertEquals(radius * 1852.0, area.center.distanceToAsDouble(point), .01)
                assertTrue(point.longitude in box.lonWest..box.lonEast)
            }
        }
    }

    @Test fun highLatitudePerimeterWidensInLongitudeAtTheSameDistance() {
        val equator = FacilitySearchArea(MapOrigin(0.0, 12.0, 50))
        val north = FacilitySearchArea(equator.origin.copy(latitude = 70.0))
        fun width(area: FacilitySearchArea) = area.ring.maxOf { it.longitude } - area.ring.minOf { it.longitude }
        assertTrue(width(north) > 2.8 * width(equator))
        for (point in north.ring) assertEquals(92600.0, north.center.distanceToAsDouble(point), .01)
    }

    @Test fun bothDateLineCrossingsFitAndDrawOnTheShortSide() {
        for (longitude in listOf(179.92, -179.92)) {
            val area = FacilitySearchArea(MapOrigin(51.0, longitude, 50))
            assertTrue(area.ring.all { it.longitude in -180.0..180.0 })
            val box = requireNotNull(mapBounds(area.ring))
            assertTrue(box.lonWest > 178 && box.lonEast < -178)
            val x = longitude.toFloat()
            val screen = Rect(x - 2, 50f, x + 2, 52f)
            var previous = Offset.Unspecified
            var segments = 0
            traceSearchRadius(area.ring, x, 360f, screen, project = {
                Offset(it.longitude.toFloat(), it.latitude.toFloat())
            }) { point, connected ->
                assertTrue(point in screen)
                if (connected) {
                    assertTrue(abs(point.x - previous.x) < .1f)
                    segments++
                }
                previous = point
            }
            assertEquals(120, segments)
        }
    }

    @Test fun aVisibleArcCanCrossTheViewportWithBothEndpointsOffscreen() {
        val screen = Rect(0f, 0f, 100f, 100f)
        val points = listOf(GeoPoint(0.0, -2.0), GeoPoint(0.0, 2.0), GeoPoint(1.0, 2.0), GeoPoint(1.0, -2.0))
        val connections = mutableListOf<Boolean>()
        traceSearchRadius(points, 0f, 3600000f, screen, project = {
            Offset(it.longitude.toFloat() * 10000, 50f - it.latitude.toFloat() * 10000)
        }) { _, connected -> connections += connected }
        assertEquals(listOf(false, true), connections)
    }

    @Test fun aRingAtTheMapEdgeDrawsBothArcsWithoutJoiningThemAcrossTheWorld() {
        val area = FacilitySearchArea(MapOrigin(0.0, 179.9, 30))
        val screen = Rect(0f, -1f, 360f, 1f)
        var left = false
        var right = false
        var previous = Offset.Unspecified
        traceSearchRadius(area.ring, 359.9f, 360f, screen, project = {
            Offset(it.longitude.toFloat() + 180f, it.latitude.toFloat())
        }) { point, connected ->
            if (connected) {
                assertTrue(abs(point.x - previous.x) < .1f)
                if (point.x in 0f..1f) left = true
                if (point.x in 359f..360f) right = true
            }
            previous = point
        }
        assertTrue(left && right)
    }

    @Test fun panningAwaySkipsTheRingAndReturningRestoresAllSegments() {
        val area = FacilitySearchArea(MapOrigin(0.0, 0.0, 10))
        val screen = Rect(0f, 0f, 100f, 100f)
        fun segments(x: Float): Int {
            var lines = 0
            traceSearchRadius(area.ring, x, 36000f, screen, project = {
                Offset(x + it.longitude.toFloat() * 100, 50f - it.latitude.toFloat() * 100)
            }) { _, connected -> if (connected) lines++ }
            return lines
        }
        assertEquals(120, segments(50f))
        assertTrue(segments(100f) in 1..119)
        assertEquals(0, segments(120f))
        assertEquals(120, segments(50f))
    }

    @Test fun legendFollowsTheQueryAndIsAbsentOnFavorites() {
        val area = MapOrigin(40.28, -74.81, 30)
        assertEquals("30 NM search radius around your location", area.searchRadiusLabel(null))
        assertEquals("10 NM search radius around KTTN", area.copy(radiusNm = 10).searchRadiusLabel("KTTN"))
        assertEquals("50 NM search radius around KSMO", area.copy(radiusNm = 50).searchRadiusLabel("KSMO"))
        assertNull(null.searchRadiusLabel(null))
    }
}
