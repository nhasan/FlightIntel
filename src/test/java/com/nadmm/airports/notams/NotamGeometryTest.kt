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
import org.junit.Assert.assertTrue
import org.junit.Test

/** With texts as NOTAMs give them */
class NotamGeometryTest {
    private fun of(text: String, q: String? = null, r: Int? = null) = NotamGeometry.of(text, q, r)

    private fun assertNear(expected: NotamPosition, actual: NotamPosition) {
        assertEquals(expected.latitude, actual.latitude, 1e-4)
        assertEquals(expected.longitude, actual.longitude, 1e-4)
    }

    @Test
    fun anObstacleIsAPoint() {
        val shapes = of("OBST TOWER LGT (ASR 1252459) 381759.60N0902415.30W (20.1NM S CPS) 1049FT (1001FT AGL) U/S")
        val point = shapes.single() as NotamShape.Point
        assertNear(NotamPosition(38 + 17 / 60.0 + 59.6 / 3600, -(90 + 24 / 60.0 + 15.3 / 3600)), point.position)
        // Without seconds' decimals, and abroad
        assertNear(NotamPosition(34.73139, -92.20083), (of("OBST CRANE (ASN UNKNOWN) 344353N0921203W (0.29NM E LIT)").single() as NotamShape.Point).position)
        assertNear(NotamPosition(-33.5, 151.25), (of("CRANE 333000S1511500E").single() as NotamShape.Point).position)
    }

    @Test
    fun aRadiusMakesACircle() {
        val circle = of("AIRSPACE NUMEROUS UAS WI AN AREA DEFINED AS 6.5NM RADIUS OF 395714N0824240W (7.1NM NW 7B4) SFC-400FT AGL")
            .single() as NotamShape.Circle
        assertEquals(6.5, circle.radiusNm, 0.0)
        assertNear(NotamPosition(39.95389, -82.71111), circle.center)
        assertEquals(0.25, (of("AIRSPACE UAS WI AN AREA DEFINED AS .25NM RADIUS OF 295943N0823740W (11.9NM SSW LCQ)").single() as NotamShape.Circle).radiusNm, 0.0)
        assertEquals(3.0, (of("WITHIN A 3 NAUTICAL MILE RADIUS OF 383112N0770200W").single() as NotamShape.Circle).radiusNm, 0.0)
    }

    @Test
    fun positionsJoinedByToOutlineAnArea() {
        val area = of(
            "AIRSPACE UAS WI AN AREA DEFINED AS 324520N1145433W (15.7NM WNW NYL) TO 324549N1144044W (6NM NW NYL) TO " +
                "324311N1144147W (5.4NM NW NYL) TO 324229N1145435W (15NM W NYL) TO POINT OF ORIGIN SFC-400FT AGL",
        ).single() as NotamShape.Area
        assertEquals(4, area.corners.size)
        // Joined by dashes, ending where it began
        val dashed = of("AREA: BOUNDED BY FLW POINTS 252745N1280336E - 242247N1271822E - 242755N1270543E - 252234N1274335E - 252745N1280336E")
            .single() as NotamShape.Area
        assertEquals(4, dashed.corners.size)
    }

    @Test
    fun aLineIsALine() {
        val line = of(
            "AIRSPACE UAS WI AN AREA DEFINED AS 0.2NM EITHER SIDE OF A LINE FM 435427N0751923W (30.6NM ESE ART) TO " +
                "435513N0751915W (30.1NM SW 1E8) TO 435559N0751900W (29.4NM SW 1E8) SFC-200FT AGL",
        ).single() as NotamShape.Line
        assertEquals(3, line.points.size)
        // Two joined positions can't outline an area
        assertTrue(of("FM 435427N0751923W TO 435513N0751915W").single() is NotamShape.Line)
    }

    @Test
    fun aListThatClosesOutlinesAnArea() {
        // Commas or line breaks between, ending where it began
        val area = of("UAS FLYING WI 363541N 0061557W, 363537N 0061626W\r\n363553N 0061633W, 363550N 0061625W, 363541N 0061557W")
            .single() as NotamShape.Area
        assertEquals(4, area.corners.size)
        // A list that doesn't close names places
        val listed = of("THR 09 431301.04N 0021739.72E, 431254.19N 0021904.86E")
        assertEquals(2, listed.size)
        assertTrue(listed.all { it is NotamShape.Point })
        // A dash at the end of a line still joins
        assertTrue(of("AIRSPACE CLSD WI AREA:\r\n650503N0781230E-650407N0781304E-\r\n650251N0780833E-650330N0780659E-650503N0781230E")
            .single() is NotamShape.Area)
    }

    @Test
    fun metricRadii() {
        assertEquals(1 / 1.852, (of("WI CIRCLE RADIUS 1KM CENTRE 605643N0705918E").single() as NotamShape.Circle).radiusNm, 1e-9)
        assertEquals(2000 / 1852.0, (of("CIRCLE RADIUS 2000M AROUND 361654.66N 0101709.01E").single() as NotamShape.Circle).radiusNm, 1e-9)
    }

    @Test
    fun separatePositionsAreSeparatePoints() {
        val shapes = of("OBST CRANES 381759N0902415W 1049FT AND 381800N0902500W 900FT")
        assertEquals(2, shapes.size)
        assertTrue(shapes.all { it is NotamShape.Point })
    }

    @Test
    fun severalAreasInOneNotam() {
        val shapes = of(
            "AREA A DEFINED AS 1NM RADIUS OF 211715N1575044W SFC-400FT AGL. " +
                "AREA B DEFINED AS 435500N1124500W TO 435500N1123900W TO 435000N1123900W TO POINT OF ORIGIN",
        )
        assertEquals(listOf(NotamShape.Circle::class, NotamShape.Area::class), shapes.map { it::class })
    }

    @Test
    fun theQLineOnlyWhenTheTextHasNoneAndItsRadiusSaysSomething() {
        // The usual 5 NM is just the airport
        assertTrue(of("RWY 06/24 CLSD", "4636N11158W", 5).isEmpty())
        val circle = of("AIRSPACE PJE", "3902N08440W", 25).single() as NotamShape.Circle
        assertNear(NotamPosition(39 + 2 / 60.0, -(84 + 40 / 60.0)), circle.center)
        assertEquals(25.0, circle.radiusNm, 0.0)
        // A whole region, or no Q-line
        assertTrue(of("AIRSPACE", "3902N08440W", 999).isEmpty())
        assertTrue(of("AIRSPACE").isEmpty())
        // The text's positions come first
        assertTrue(of("OBST 381759N0902415W", "3834N09009W", 25).single() is NotamShape.Point)
    }

    @Test
    fun whatIsNotAPosition() {
        // Minutes past 59, idents and frequencies
        assertTrue(of("OBST 386159N0902415W").isEmpty())
        assertTrue(of("RWY 06/24 CLSD 1200-2359 MON-FRI 122.800").isEmpty())
    }

    @Test
    fun theAirportIsShownWhenNear() {
        val ttn = NotamPosition(40.2767, -74.8135)
        assertTrue(NotamGeometry.near(ttn, listOf(NotamShape.Point(NotamPosition(40.30, -74.70)))))
        assertFalse(NotamGeometry.near(ttn, listOf(NotamShape.Point(NotamPosition(41.5, -74.8)))))
        // 1 degree of latitude is 60 NM
        assertEquals(60.0, NotamGeometry.distanceNm(NotamPosition(40.0, -75.0), NotamPosition(41.0, -75.0)), 0.1)
    }

    @Test
    fun obstacleHeights() {
        assertEquals(1126 to 999, NotamGeometry.obstacleHeights("OBST TOWER LGT (ASR 1059251) 344357.30N0784701.10W (10.1NM S 2GC) 1126FT (999FT AGL) U/S"))
        assertEquals(1901 to 291, NotamGeometry.obstacleHeights("OBST TOWER LGT 472437.30N1191527.90W (6.0NM W 5W1) 1900.9FT (291.0FT AGL) U/S"))
        assertEquals(null, NotamGeometry.obstacleHeights("OBST CRANE (ASN UNKNOWN) 344353N0921203W (0.29NM E LIT) UNKNOWN"))
    }

    @Test
    fun whereFromTheAirport() {
        val ttn = NotamPosition(40.0, -75.0)
        assertEquals(0.0, NotamGeometry.bearing(ttn, NotamPosition(41.0, -75.0)), 1e-9)
        assertEquals(180.0, NotamGeometry.bearing(ttn, NotamPosition(39.0, -75.0)), 1e-9)
        assertEquals(90.0, NotamGeometry.bearing(NotamPosition(0.0, 0.0), NotamPosition(0.0, 1.0)), 1e-9)
        assertEquals(270.0, NotamGeometry.bearing(NotamPosition(0.0, 0.0), NotamPosition(0.0, -1.0)), 1e-9)
        // A point's position, a circle's center, the middle of the rest
        assertEquals(NotamPosition(39.0, -75.0), NotamGeometry.middle(listOf(NotamShape.Circle(NotamPosition(39.0, -75.0), 1.0))))
        assertEquals(
            NotamPosition(40.5, -74.5),
            NotamGeometry.middle(listOf(NotamShape.Line(listOf(NotamPosition(40.0, -75.0), NotamPosition(41.0, -74.0))))),
        )
        assertEquals(null, NotamGeometry.middle(emptyList()))
    }

    @Test
    fun whatANotamSaysItsMeasuredFrom() {
        val stated = NotamGeometry.statedReference(
            "OBST CRANE (ASN UNKNOWN) 463545N1120106W (2.76NM SW HLN) UNKNOWN (170FT AGL) FLAGGED AND LGTD",
        )!!
        assertEquals("HLN", stated.ident)
        assertEquals(2.76, stated.distanceNm, 0.0)
        assertNear(NotamPosition(46 + 35 / 60.0 + 45 / 3600.0, -(112 + 1 / 60.0 + 6 / 3600.0)), stated.position)
        // The position just before the note, and a note without one isn't one
        assertEquals("7B4", NotamGeometry.statedReference(
            "AIRSPACE UAS WI AN AREA DEFINED AS 6.5NM RADIUS OF 395714N0824240W (7.1NM NW 7B4) SFC-400FT AGL")!!.ident)
        assertEquals(null, NotamGeometry.statedReference("RWY 06/24 CLSD (2.0NM S TTN)"))
        assertEquals(null, NotamGeometry.statedReference("OBST TOWER 381759N0902415W 1049FT"))

        // HLN's airport and its VORTAC, 1.2 NM apart: the crane is 2.76 NM from the VORTAC
        val airport = NotamReference("HLN", NotamPosition(46.606806, -111.982751), airport = true)
        val vortac = NotamReference("HLN VORTAC", NotamPosition(46.6068, -111.9533), airport = false)
        assertEquals(vortac, NotamGeometry.matchReference(stated, listOf(airport, vortac)))
        // A navaid on the field: both match, and the airport is taken
        val onField = vortac.copy(position = NotamPosition(46.6060, -111.9840))
        val near = stated.copy(distanceNm = NotamGeometry.distanceNm(airport.position, stated.position))
        assertEquals(airport, NotamGeometry.matchReference(near, listOf(onField, airport)))
        // Neither at the distance stated
        assertEquals(null, NotamGeometry.matchReference(stated.copy(distanceNm = 9.0), listOf(airport, vortac)))
    }

    @Test
    fun aLonePointOrNorthSouthLineGetsALocalViewport() {
        val [west, east] = NotamGeometry.mapLongitudes(listOf(-121.6, -121.6), 0.04)
        assertEquals(-121.62, west, 1e-9)
        assertEquals(-121.58, east, 1e-9)
        val [left, right] = NotamGeometry.mapLongitudes(listOf(179.99), 0.04)
        assertEquals(179.97, left, 1e-9)
        assertEquals(-179.99, right, 1e-9)
    }

    @Test
    fun fitAndReferenceCrossTheDateLineByTheShortRoute() {
        val points = listOf(NotamPosition(53.0, 179.8), NotamPosition(53.2, -179.9))
        val bounds = NotamGeometry.mapLongitudes(points.map { it.longitude }, 0.04)
        assertEquals(179.8 to -179.9, bounds)
        val middle = requireNotNull(NotamGeometry.middle(listOf(NotamShape.Line(points))))
        assertEquals(179.95, middle.longitude, 1e-9)
        assertTrue(NotamGeometry.near(NotamPosition(53.1, 180.0), listOf(NotamShape.Line(points))))
    }
}
