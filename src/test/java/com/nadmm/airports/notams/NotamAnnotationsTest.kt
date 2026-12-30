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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotamAnnotationsTest {
    private fun notice(body: String) = NotamItem.from(Notam().apply { text = body }, "SFO")
    private val origin = NotamPosition(0.0, 0.0)
    private val airport = NotamReference("APT", origin, airport = true)

    @Test fun obstacleSizeUsesRoundedAglWhileHeightShowsMslFirst() {
        val short = checkNotNull(notice("OBST CRANE 373709N1222313W 1126FT (999FT AGL)").mapObstacle())
        assertFalse(short.tall)
        assertEquals("1,126' (999')", short.label)

        val tall = checkNotNull(notice("OBST TOWER LGT 373709N1222313W 1575FT (999.6FT AGL) U/S").mapObstacle())
        assertTrue(tall.tall)
        assertEquals("1,575' (1,000')", tall.label)
    }

    @Test fun missingHeightsAndMultiplePositionsNeverBorrowAHeight() {
        for (body in listOf(
            "OBST CRANE 373709N1222313W UNKNOWN (1200FT AGL)",
            "OBST CRANES 373709N1222313W 1300FT (1200FT AGL) AND 373906N1222410W 400FT (300FT AGL)",
        )) {
            val obstacle = checkNotNull(notice(body).mapObstacle())
            assertNull(obstacle.label)
            assertFalse(obstacle.tall)
        }
        assertNull(notice("AIRSPACE POINT 373709N1222313W 1300FT (1200FT AGL)").mapObstacle())
    }

    @Test fun nearbyAirportAndDistanceHaveIndependentThresholds() {
        val degree = NotamGeometry.distanceNm(origin, NotamPosition(0.0, 1.0))
        fun at(nm: Double) = NotamMapReferences(
            listOf(NotamShape.Point(NotamPosition(0.0, nm / degree))), airport, null, null,
        )
        val close = at(0.499)
        assertEquals(listOf(airport), close.points)
        assertNull(close.distance)
        assertEquals("0.5 NM E", at(0.5).distance?.label(0.0))
        assertEquals("30.0 NM SE", at(29.999).distance?.label(45.0))
        val far = at(30.001)
        assertTrue(far.points.isEmpty())
        assertNull(far.distance)
    }

    @Test fun resolvedReferenceMeasuresToItsStatedPointAndFallbackUsesTheMiddle() {
        val navaid = NotamReference("NAV VORTAC", NotamPosition(0.0, .1), airport = false)
        val end = NotamPosition(.1, .1)
        val stated = StatedReference(end, 6.0, "NAV")
        val shapes = listOf(NotamShape.Line(listOf(origin, end)))
        val resolved = NotamMapReferences(shapes, airport, navaid, stated)
        assertEquals(listOf(navaid, airport), resolved.points)
        assertEquals(end, resolved.distance?.to)
        assertEquals("6.0 NM N", resolved.distance?.label(0.0))

        val fallback = NotamMapReferences(shapes, airport, null, stated)
        assertEquals(listOf(airport), fallback.points)
        assertEquals(NotamPosition(.05, .05), fallback.distance?.to)
        assertEquals("4.2 NM NE", fallback.distance?.label(0.0))
        assertTrue(NotamMapReferences(shapes, null, null, stated).points.isEmpty())
    }

    @Test fun coincidentReferencesKeepTheNamedPointAndUseTheShortDateLineMidpoint() {
        val named = NotamReference("NAV VOR", NotamPosition(53.0, 179.9), airport = false)
        val end = NotamPosition(53.0, -179.9)
        val references = NotamMapReferences(
            listOf(NotamShape.Point(end)), airport.copy(position = named.position), named, StatedReference(end, 7.2, "NAV"),
        )
        assertEquals(listOf(named), references.points)
        assertEquals(NotamPosition(53.0, 180.0), references.distance?.midpoint)
        assertEquals("7.2 NM E", references.distance?.label(0.0))
    }
}
