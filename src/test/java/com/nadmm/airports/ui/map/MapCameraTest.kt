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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.osmdroid.util.GeoPoint

class MapCameraTest {
    @Test fun aDateLineCrossingUsesTheShortIntervalForFacilitiesAndTfrAreas() {
        val area = requireNotNull(mapBounds(listOf(
            GeoPoint(51.77, -178.2), GeoPoint(52.71, 174.1), GeoPoint(52.04, 179.5),
        )))
        assertEquals(52.71, area.latNorth, 0.0)
        assertEquals(51.77, area.latSouth, 0.0)
        assertEquals(174.1, area.lonWest, 0.0)
        assertEquals(-178.2, area.lonEast, 0.0)
    }

    @Test fun fitHandlesEmptyResultsAndSinglePoints() {
        assertNull(mapBounds(emptyList()))
        val point = GeoPoint(40.28, -74.81)
        val box = requireNotNull(mapBounds(listOf(point, point)))
        assertEquals(point.latitude, box.latNorth, 0.0)
        assertEquals(point.latitude, box.latSouth, 0.0)
        assertEquals(point.longitude, box.lonWest, 0.0)
        assertEquals(point.longitude, box.lonEast, 0.0)
    }
}
