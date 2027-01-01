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

package com.nadmm.airports.afd.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.nadmm.airports.afd.AirportFilter
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.afd.AirportOptions
import com.nadmm.airports.afd.AirportOrder
import com.nadmm.airports.afd.AirportResults
import com.nadmm.airports.afd.AirportRunway
import com.nadmm.airports.afd.RunwayEnds
import com.nadmm.airports.afd.useForeignSymbol
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.layoutSectionalLabels
import com.nadmm.airports.ui.map.mapActionBounds
import com.nadmm.airports.ui.map.pickFacility
import com.nadmm.airports.ui.map.sameLocationsAs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportMarkerTest {
    private val paved = AirportRunway("13/31", 2441, 142, "ASPH-G")
    private val field = AirportListDataModel(
        siteNumber = "123A", icao = "KZZZ", faa = "ZZZ", name = "Alpine", city = "Example",
        state = "CA", use = "PU", tower = "Y", status = "O", elevation = 321f,
        ctaf = "", unicom = "", fuel = "100LL", latitude = 37.45, longitude = -122.11,
        longestRunway = paved, mapRunways = listOf(paved),
    )
    private val viewport = Rect(0f, 0f, 360f, 480f)
    private val measure: (List<String>) -> Float = { lines -> lines.maxOf { it.length } * 7f }

    @Test fun filteredMapUsesCardRowsAndSiteNumbersRegardlessOfListOrder() {
        val second = field.copy(siteNumber = "125A", icao = null, faa = "2XX", name = "Birch")
        val rows = listOf(field, second, field.copy(siteNumber = "321H", tower = "N"))
        val options = AirportOptions(AirportOrder.NAME).toggle(AirportFilter.TOWERED)
        val results = AirportResults(rows, options)
        val markers = airportMarkers(results.visible)
        assertEquals("2 of 3 airports", results.countLabel)
        assertEquals(listOf(second, field), markers.map { it.marker.airport })
        assertEquals(listOf("125A", "123A"), markers.map { it.marker.id })
        assertEquals(markers.map { it.marker.id }, airportMarkers(results.visible.reversed()).map { it.marker.id })
    }

    @Test fun favoritesCanBePlottedWithoutDeviceLocationAndInvalidCoordinatesAreSkipped() {
        val rows = listOf(
            field, field.copy(latitude = null), field.copy(longitude = null),
            field.copy(latitude = 86.0), field.copy(longitude = -181.0), field.copy(latitude = Double.NaN),
        )
        val plotted = airportMarkers(rows).single()
        assertNull(plotted.marker.airport.position)
        assertEquals(37.45, plotted.point.latitude, 0.00001)
        assertEquals(-122.11, plotted.point.longitude, 0.00001)
    }

    @Test fun referenceReplacesTheDotAndGetsFirstTapAtASharedLocation() {
        val neighbor = field.copy(siteNumber = "001A", faa = "AAA")
        val results = AirportResults(listOf(neighbor, field), AirportOptions(AirportOrder.NAME), field.siteNumber)
        val markers = airportMarkers(results.mapRows).map { it.marker }
        val [reference, other] = markers
        assertEquals(field.siteNumber, reference.id)
        assertTrue(reference.replacesOriginDot)
        assertFalse(other.replacesOriginDot)
        assertEquals(field.mapRunways, reference.airport.mapRunways)
        assertEquals(field.siteNumber, pickFacility(markers, Offset.Zero, null))
        assertEquals(neighbor.siteNumber, pickFacility(markers, Offset.Zero, field.siteNumber))
    }

    @Test fun favoritesFitFollowsMatchingLocationsEvenWhenTheCountStaysTheSame() {
        val coast = field.copy(siteNumber = "853A", icao = "KHAF", latitude = 37.51, longitude = -122.50, tower = "N")
        val fields = listOf(field.copy(fuel = ""), coast)
        fun filtered(filter: AirportFilter) = airportMarkers(
            AirportResults(fields, AirportOptions(AirportOrder.NAME).toggle(filter)).visible,
        )
        val towered = filtered(AirportFilter.TOWERED)
        val other = filtered(AirportFilter.FUEL)
        assertEquals(1, towered.size)
        assertEquals(1, other.size)
        assertFalse(towered.sameLocationsAs(other))
        assertTrue(towered.sameLocationsAs(airportMarkers(listOf(field.copy(distance = 5f)))))
        assertTrue(airportMarkers(fields).sameLocationsAs(airportMarkers(fields).reversed()))
    }

    @Test fun hardSurfaceThresholdsUseFeetAndOnlyPublishedHeadings() {
        fun icon(feet: Int, surface: String, heading: Int? = 142) = AirportMarker(
            field.copy(mapRunways = listOf(AirportRunway("13/31", feet, heading, surface))),
        ).icon
        assertEquals(AirportShape.OPEN, icon(1499, "ASPH").shape)
        assertEquals(AirportShape.HARD, icon(1500, "CONC-G").shape)
        assertEquals(AirportShape.HARD, icon(8069, "PEM").shape)
        assertEquals(AirportShape.DIAGRAM, icon(8070, "ASPH-CONC").shape)
        assertEquals(AirportShape.OPEN, icon(9000, "TURF").shape)
        val missing = icon(9000, "ASPH", heading = null)
        assertEquals(AirportShape.HARD, missing.shape)
        assertTrue(missing.runways.isEmpty())
    }

    @Test fun crossingRunwaysUseTrueHeadingsAndExcludeWaterEvenWhenItIsLongest() {
        val water = AirportRunway("18/36", 11000, 180, "WATER-G")
        val cross = AirportRunway("04/22", 1700, 52, "CONC-G")
        val icon = AirportMarker(field.copy(longestRunway = water, mapRunways = listOf(water, paved, cross))).icon
        assertEquals(AirportShape.HARD, icon.shape)
        assertTrue(icon.waterway)
        assertEquals(listOf(runwayDirection(52), runwayDirection(142)), icon.runways.map { it.direction })
        assertTrue(icon.runways.all { it.center == Offset.Zero })
    }

    @Test fun grassStripsDoNotChangeThePavedPatternOrStandInForMissingHeadings() {
        val turf = AirportRunway("04/22", 5200, 52, "TURF-G")
        val parallel = AirportRunway("13R/31L", 2200, 142, "GRASS")
        val mixed = field.copy(mapRunways = listOf(turf, paved, parallel))
        assertEquals(AirportMarker(field).icon, AirportMarker(mixed).icon)
        val noHeading = mixed.copy(mapRunways = listOf(turf, paved.copy(surface = "CONC", trueHeading = null)))
        assertTrue(AirportMarker(noHeading).icon.runways.isEmpty())
        assertEquals(AirportShape.OPEN, AirportMarker(mixed.copy(mapRunways = listOf(turf))).icon.shape)
    }

    @Test fun runwaySuffixAloneDoesNotImplyWater() {
        val icon = AirportMarker(field.copy(mapRunways = listOf(paved.copy(id = "10W/28W")))).icon
        assertEquals(AirportShape.HARD, icon.shape)
        assertFalse(icon.waterway)
    }

    @Test fun shorterParallelRunwaysShareADiskRegardlessOfRowOrder() {
        val left = AirportRunway("01L/19R", 6800, 28, "CONC")
        val right = AirportRunway("01R/19L", 5900, 28, "ASPH")
        val icon = AirportMarker(field.copy(mapRunways = listOf(left, right))).icon
        assertEquals(AirportShape.HARD, icon.shape)
        assertTrue(icon.largeDisk)
        assertTrue(icon.fuel)
        assertEquals(2, icon.runways.map { it.center }.distinct().size)
        assertEquals(icon.runways, AirportMarker(field.copy(mapRunways = listOf(right, left))).icon.runways)
        assertTrue(runwayPattern(listOf(left, right, paved), 6800).diagram)
        assertTrue(runwayPattern(listOf(left.copy(lengthFeet = 8070), right), 8070).diagram)
    }

    @Test fun haywardKeepsBothProportionalRunwaysInsideOneCircleWithOrWithoutCoordinates() {
        val left = AirportRunway("10L/28R", 3108, 120, "ASPH-G",
            RunwayEnds(37.66247844, -122.12726369, 37.65822867, -122.11795214))
        val right = AirportRunway("10R/28L", 5694, 120, "ASPH-E",
            RunwayEnds(37.66204722, -122.1297935, 37.654263, -122.11273617))
        val runways = listOf(left, right)
        for (pair in listOf(runways, runways.map { it.copy(ends = null) })) {
            val icon = airportSymbol(field.copy(icao = "KHWD", faa = "HWD", mapRunways = pair))
            assertEquals(AirportShape.HARD, icon.shape)
            assertTrue(icon.largeDisk)
            val [short, long] = icon.runways
            assertEquals(3108f / 5694f, short.halfLength / long.halfLength, .0001f)
            val delta = long.center - short.center
            val across = delta.y * short.direction.x - delta.x * short.direction.y
            assertEquals(1.5f, across - RUNWAY_WIDTH, .0001f)
            assertEquals(long.direction, short.direction)
            for (line in icon.runways) {
                val end = line.direction * line.halfLength
                val side = Offset(-line.direction.y, line.direction.x) * (RUNWAY_WIDTH / 2)
                for (tip in listOf(line.center - end, line.center + end)) {
                    assertTrue((tip + side).getDistance() < 8.5f)
                    assertTrue((tip - side).getDistance() < 8.5f)
                }
            }
        }
    }

    @Test fun reidHillviewAndSanJoseShareTheSameScaleWithOrWithoutCoordinates() {
        val rhv = listOf(
            AirportRunway("13L/31R", 3100, 143, "ASPH-F",
                RunwayEnds(37.33651369, -121.82260172, 37.32972519, -121.81616794)),
            AirportRunway("13R/31L", 3099, 143, "ASPH-F",
                RunwayEnds(37.33601503, -121.82342503, 37.32922961, -121.81699264)),
        )
        val sjc = listOf(
            AirportRunway("12L/30R", 11000, 139, "CONC-G",
                RunwayEnds(37.37499447, -121.94017719, 37.35225911, -121.91525575)),
            AirportRunway("12R/30L", 11000, 139, "CONC-G",
                RunwayEnds(37.37372964, -121.94198875, 37.35099356, -121.91706750)),
        )
        for (coordinates in listOf(true, false)) {
            fun pattern(runways: List<AirportRunway>) = runwayPattern(
                if (coordinates) runways else runways.map { it.copy(ends = null) },
                runways.maxOf { it.lengthFeet },
            )
            val short = pattern(rhv)
            val long = pattern(sjc)
            assertFalse(short.diagram)
            assertTrue(long.diagram)
            val [left, right] = short.lines
            assertEquals(3100f / 600, left.halfLength * 2, .0001f)
            for (runway in long.lines) {
                assertEquals(11000f / 600, runway.halfLength * 2, .0001f)
                assertEquals(3100f / 11000, left.halfLength / runway.halfLength, .0001f)
                assertEquals(3099f / 11000, right.halfLength / runway.halfLength, .0001f)
            }
        }
    }

    @Test fun fitLimitsApplyToTheWholePatternAndPreserveRelativeLengths() {
        fun pattern(feet: Int) = runwayPattern(listOf(
            AirportRunway("09/27", feet, 90, "CONC"),
            AirportRunway("18/36", feet / 2, 180, "ASPH"),
        ), feet)
        val small = pattern(1800)
        val typical = pattern(4800)
        val longestInDisk = pattern(8069)
        val large = pattern(16000)
        assertEquals(4f, small.lines.first().halfLength * 2, .0001f)
        assertEquals(8f, typical.lines.first().halfLength * 2, .0001f)
        assertEquals(8069f / 600, longestInDisk.lines.first().halfLength * 2, .0001f)
        assertEquals(19f, large.lines.first().halfLength * 2, .0001f)
        for (result in listOf(small, typical, large)) {
            val [long, short] = result.lines
            assertEquals(.5f, short.halfLength / long.halfLength, .0001f)
        }
    }

    @Test fun shortRunwaysRetainTheirActualLengthRatioEvenInOlderCatalogs() {
        val long = AirportRunway("18/36", 10000, 180, "CONC")
        val short = AirportRunway("09/27", 1600, 90, "ASPH")
        val [east, south] = runwayPattern(listOf(long, short), 10000).lines
        assertEquals(.16f, east.halfLength / south.halfLength, .0001f)
    }

    @Test fun diskAndDiagramRunwaysShareOneWhiteWidthWithTheBorderOutside() {
        val long = AirportRunway("09L/27R", 10000, 90, "CONC", RunwayEnds(42.0, -75.04, 42.0, -75.003))
        val short = AirportRunway("09R/27L", 2000, 90, "ASPH", RunwayEnds(41.999, -75.01, 41.999, -75.0026))
        val disk = runwayPattern(listOf(short), 2000)
        val parallel = runwayPattern(listOf(long, short), 10000)
        val schematic = runwayPattern(listOf(long.copy(ends = null), short.copy(ends = null)), 10000)
        val single = runwayPattern(listOf(long), 10000)
        assertFalse(disk.diagram)
        assertTrue(single.diagram && parallel.diagram && schematic.diagram)
        val lines = disk.lines + single.lines + parallel.lines + schematic.lines
        assertEquals(6, lines.size)
        assertEquals(1.5f, RUNWAY_WIDTH, 0f)
        assertEquals(2.5f, RUNWAY_BORDER, 0f)
        val edge = Offset(0f, RUNWAY_WIDTH / 2)
        for (line in lines) {
            assertEquals(-RUNWAY_BORDER, line.diagramClearance(line.center + edge), .0001f)
            assertEquals(-RUNWAY_BORDER, line.diagramClearance(line.center - edge), .0001f)
        }
        val [north, south] = parallel.lines
        assertEquals(1.5f, south.center.y - north.center.y - RUNWAY_WIDTH, .0001f)
        assertEquals(0f, south.center.y + north.center.y, .0001f)
        assertTrue(south.center.x > north.center.x)
        assertEquals(.2f, south.halfLength / north.halfLength, .0001f)
    }

    @Test fun widelySeparatedParallelsUseTheSameGapEvenWithReversedEnds() {
        val north = AirportRunway("09L/27R", 10000, 90, "CONC", RunwayEnds(0.0, 0.0, 0.0, .027))
        val south = AirportRunway("09R/27L", 10000, 270, "ASPH", RunwayEnds(-.01, .027, -.01, 0.0))
        val [left, right] = runwayPattern(listOf(south, north), 10000).lines
        val separation = right.center.y - left.center.y
        assertEquals(1.5f, separation - RUNWAY_WIDTH, .0001f)
        assertEquals(0f, left.center.y + right.center.y, .0001f)
        assertEquals(0f, (left.direction + right.direction).getDistance(), .0001f)
    }

    @Test fun nearlyParallelRunwaysUseTheLongestAxisForAnEvenGapAtBothEnds() {
        val north = AirportRunway("09L/27R", 9000, 88, "CONC", RunwayEnds(0.0, 0.0, .001, .025))
        val south = AirportRunway("09R/27L", 10000, 90, "ASPH", RunwayEnds(-.002, 0.0, -.002, .027))
        val [left, right] = runwayPattern(listOf(north, south), 10000).lines
        assertEquals(Offset(1f, 0f), right.direction)
        assertEquals(right.direction, left.direction)
        assertEquals(1.5f, right.center.y - left.center.y - RUNWAY_WIDTH, .0001f)
    }

    @Test fun sixSchematicParallelsKeepTheSameGapBetweenEveryPairOfWhiteBars() {
        val runways = listOf("09L", "09C", "09R", "10L", "10C", "10R").map {
            AirportRunway(it, 10000, 90, "CONC")
        }
        val lines = runwayPattern(runways, 10000).lines
        assertEquals(6, lines.size)
        for ([first, second] in lines.zipWithNext()) {
            assertEquals(1.5f, second.center.y - first.center.y - RUNWAY_WIDTH, .0001f)
        }
        assertEquals(-lines.last().center.y, lines.first().center.y, .0001f)
    }

    @Test fun detroitParallelRunwaysKeepTheirOutlineAndHaloInsideTheMarkerWithoutCoordinates() {
        val runways = listOf("03L/21R" to 8501, "03R/21L" to 10001, "04L/22R" to 10000, "04R/22L" to 12003)
            .map { [id, length] -> AirportRunway(id, length, 29, "CONC") }
        val marker = AirportMarker(field.copy(mapRunways = runways))
        assertEquals(4, marker.icon.runways.size)
        val border = RUNWAY_BORDER + 1f
        for (line in marker.icon.runways) {
            val end = line.direction * (line.halfLength + border)
            val side = Offset(-line.direction.y, line.direction.x) * (RUNWAY_WIDTH / 2 + border)
            for (corner in listOf(end + side, end - side, -end + side, -end - side)) {
                assertTrue(marker.symbolBounds().contains(line.center + corner))
                assertTrue(marker.symbolBounds(selected = true).contains(line.center + corner))
            }
        }
    }

    @Test fun beaconClearanceIncludesTheOutlineAtTheSidesAndEnds() {
        val center = Offset(2f, -3f)
        val line = RunwayStroke(runwayDirection(35), center, 7f)
        val end = line.direction * (line.halfLength + RUNWAY_BORDER)
        val side = runwayDirection(125) * (RUNWAY_WIDTH / 2 + RUNWAY_BORDER)
        for (offset in listOf(end, -end, side, -side, end + side, -end - side)) {
            assertEquals(0f, line.diagramClearance(center + offset), .0001f)
        }
    }

    @Test fun newarkKeepsStaggeredParallelsAndCrossingNearTheNorthEnd() {
        val left = AirportRunway("04L/22R", 11000, 26, "ASPH",
            RunwayEnds(40.67538141, -74.17944877, 40.70255994, -74.16217175))
        val right = AirportRunway("04R/22L", 9999, 26, "ASPH",
            RunwayEnds(40.67758408, -74.17424513, 40.70228891, -74.15853766))
        val cross = AirportRunway("11/29", 6725, 95, "ASPH",
            RunwayEnds(40.70280436, -74.18070741, 40.70119941, -74.15654350))
        val pattern = runwayPattern(listOf(right, cross, left), 11000)
        assertEquals(pattern, runwayPattern(listOf(left, right, cross), 11000))
        val [west, east, crossing] = pattern.lines
        assertEquals(6725f / 11000f, crossing.halfLength / west.halfLength, .0001f)
        assertTrue(west.center.x < east.center.x)
        val delta = east.center - west.center
        assertTrue(delta.x * west.direction.x + delta.y * west.direction.y > 0f)
        assertTrue(crossing.center.y < west.center.y - west.halfLength * .75f)
        assertTrue(east.direction.x > 0 && east.direction.y < 0)
        for (line in pattern.lines) {
            val half = line.direction * line.halfLength
            assertTrue((line.center + half).getDistance() <= 9.501f)
            assertTrue((line.center - half).getDistance() <= 9.501f)
        }
    }

    @Test fun physicalEndsGiveTheTrueAxisAcrossTheDateLineEvenWithoutNumericHeadings() {
        val east = paved.copy(trueHeading = null, ends = RunwayEnds(53.0, 179.994, 53.0, -179.995))
        val north = AirportRunway("18/36", 1800, surface = "ASPH",
            ends = RunwayEnds(52.997, -179.999, 53.002, -179.999))
        val [across, up] = runwayPattern(listOf(east, north), 2441).lines
        assertTrue(across.direction.x > .99f)
        assertTrue(up.direction.y < -.99f)
        assertTrue(up.center.x > across.center.x)
        assertEquals(2441f / 600, across.halfLength * 2, .0001f)
    }

    @Test fun softFieldRingsAndFuelReflectMilitaryJointAndPrivateUse() {
        val soft = field.copy(mapRunways = listOf(paved.copy(surface = "GRVL")))
        val military = AirportMarker(soft.copy(use = "PR", ownershipType = "MA")).icon
        val joint = AirportMarker(soft.copy(jointUseCode = "Y")).icon
        val restricted = AirportMarker(soft.copy(use = "PR")).icon
        assertEquals(AirportShape.MILITARY, military.shape)
        assertFalse(military.fuel)
        assertEquals(AirportShape.MILITARY, joint.shape)
        assertTrue(joint.fuel)
        assertEquals(AirportShape.PRIVATE, restricted.shape)
        assertFalse(restricted.fuel)
    }

    @Test fun beaconNeedsItsOwnSunsetToSunriseSchedule() {
        val lit = field.copy(lightingSchedule = "SS-SR", beaconSchedule = "SEE RMK")
        val unlit = AirportMarker(lit).icon
        assertFalse(unlit.beacon)
        assertTrue(unlit.topFuelTick)
        val icon = AirportMarker(field.copy(beaconSchedule = "SS-SR")).icon
        assertTrue(icon.beacon)
        assertTrue(icon.fuel)
        assertFalse(icon.topFuelTick)
        assertFalse(AirportMarker(field.copy(fuel = "")).icon.fuel)
    }

    @Test fun circularSymbolsCenterTheBeaconAboveTheRunwaysAndKeepItsHaloInsideTheMarker() {
        val pair = listOf(paved, paved.copy(id = "13R/31L"))
        for (runways in listOf(emptyList(), listOf(paved), pair)) {
            for (fuel in listOf("", "100LL")) {
                val airport = field.copy(mapRunways = runways, fuel = fuel, beaconSchedule = "SS-SR")
                val marker = AirportMarker(airport)
                val icon = marker.icon
                assertEquals(fuel.isNotEmpty(), icon.fuel)
                assertFalse(icon.topFuelTick)
                assertEquals(0f, icon.beaconCenter.x, 0f)
                assertTrue(icon.beaconCenter.y < -icon.circleRadius)
                val tip = beaconLowerTip * BEACON_SCALE
                for (x in listOf(-tip.x, tip.x)) {
                    val point = icon.beaconCenter + Offset(x, tip.y)
                    assertEquals(icon.circleRadius, point.getDistance(), .0001f)
                }
                val notch = icon.beaconCenter.y + 1.55f * BEACON_SCALE
                assertTrue(notch < -icon.circleRadius)
                val top = icon.beaconCenter.y - (3.6f + .75f) * BEACON_SCALE
                assertTrue(marker.symbolBounds().top <= top)
                assertTrue(marker.symbolBounds(selected = true).top <= top)
            }
        }
    }

    @Test fun labelAboveASelectedAirportClearsTheBeaconWithoutMovingTheAirport() {
        val marker = AirportMarker(field.copy(beaconSchedule = "SS-SR"))
        val center = Offset(100f, 220f)
        marker.center = center
        for (selected in listOf(null, marker.id)) {
            layoutSectionalLabels(listOf(marker), viewport, null, selected, 6.0, measure, Rect(0f, 244f, 360f, 480f))
            assertEquals(center, marker.center)
            assertFalse(marker.bounds.isEmpty)
            assertTrue(marker.bounds.bottom < marker.symbol.top)
        }
    }

    @Test fun beaconKeepsClearOfAChartedDiagonalRunway() {
        fun icon(heading: Int) = AirportMarker(
            field.copy(beaconSchedule = "SS-SR", mapRunways = listOf(paved.copy(lengthFeet = 9700, trueHeading = heading))),
        ).icon
        assertTrue(icon(45).beaconCenter.x < 0)
        assertTrue(icon(135).beaconCenter.x > 0)
    }

    @Test fun foreignRingRequiresAForeignFieldAndAnOutsideCenter() {
        val centers = setOf("ZMA", "ZSE")
        val foreign = field.copy(state = "", boundaryCenter = "ZVR")
        assertFalse(foreign.copy(state = "WA").useForeignSymbol(centers))
        assertFalse(foreign.copy(boundaryCenter = "ZMA").useForeignSymbol(centers))
        assertFalse(foreign.copy(boundaryCenter = "").useForeignSymbol(centers))
        assertFalse(foreign.useForeignSymbol(emptySet()))
        val icon = AirportMarker(foreign.copy(foreignMapSymbol = foreign.useForeignSymbol(centers))).icon
        assertEquals(AirportShape.FOREIGN, icon.shape)
        assertFalse(icon.fuel)
        assertTrue(icon.runways.isEmpty())
    }

    @Test fun facilityTypeAndClosureOverrideRunwayPatterns() {
        fun icon(suffix: Char, status: String = "O") = AirportMarker(
            field.copy(siteNumber = "123$suffix", status = status, beaconSchedule = "SS-SR"),
        ).icon
        assertEquals(AirportShape.HELIPORT, icon('H').shape)
        assertEquals(AirportShape.ULTRALIGHT, icon('U').shape)
        assertEquals(AirportShape.SEAPLANE, icon('C').shape)
        assertTrue(icon('C').fuel)
        assertFalse(icon('H').fuel)
        assertTrue(icon('H').runways.isEmpty())
        for (status in listOf("CI", "CP")) {
            val closed = icon('H', status)
            assertEquals(AirportShape.CLOSED, closed.shape)
            assertTrue(closed.runways.isEmpty())
            assertFalse(closed.fuel)
            assertFalse(closed.beacon)
        }
    }

    @Test fun zoomAddsFieldFiguresThenFrequenciesAndNameWithTheEntireLabelTappable() {
        val airport = field.copy(tower = "N", ctaf = "122.900", rightTraffic = listOf("31"))
        val marker = AirportMarker(airport).apply { center = Offset(190f, 170f) }
        val markers = listOf(marker)
        fun lines(zoom: Double): List<String> {
            layoutSectionalLabels(markers, viewport, null, null, zoom, measure)
            return marker.block.lines
        }
        assertEquals(listOf("ZZZ"), lines(6.0))
        assertEquals(listOf("ZZZ", "321 – 24"), lines(8.0))
        assertEquals(listOf("ZZZ", "122.9 🅒", "321 – 24"), lines(9.0))
        assertEquals(listOf("ALPINE (ZZZ)", "321 – 24", "122.9 🅒", "RP 31"), lines(11.0))
        val lastLine = Offset(marker.bounds.center.x, marker.bounds.bottom - 7f)
        assertEquals(marker.id, pickFacility(markers, lastLine, null))
        assertEquals(listOf("ZZZ"), lines(6.0))
        assertNull(pickFacility(markers, lastLine, null))
    }

    @Test fun shortHeadingKeepsTheDataWhenTheFullNameIsTooWide() {
        val airport = field.copy(
            name = "Albertville Rgnl/Thomas J Brumlik Fld", tower = "N", rightTraffic = listOf("13"),
        )
        val marker = AirportMarker(airport).apply { center = Offset(65f, 125f) }
        layoutSectionalLabels(listOf(marker), Rect(0f, 0f, 150f, 260f), null, null, 11.0, measure)
        assertEquals(listOf("ZZZ", "321 – 24", "RP 13"), marker.block.lines)
    }

    @Test fun crowdedLabelsStayClearOfSymbolsLocationScaleAndButtons() {
        val origin = Offset(180f, 240f)
        val markers = List(30) { index ->
            marker(index, 176f + index % 6 * 33f, 300f + index / 6 * 36f)
        }
        for (selected in listOf(null, markers.first().id)) {
            layoutSectionalLabels(markers, viewport, origin, selected, 11.0, measure)
            val labeled = markers.filterNot { it.bounds.isEmpty }
            assertTrue(labeled.size in 1..<markers.size)
            for (marker in labeled) {
                val label = marker.bounds
                assertTrue(label.left >= 0 && label.right <= viewport.right)
                assertTrue(label.top >= 0 && label.bottom < viewport.bottom - 25f)
                assertFalse(label.overlaps(Rect(origin, 8f)))
                assertFalse(label.overlaps(mapActionBounds(viewport, popup = selected != null)))
                assertFalse(markers.any { label.overlaps(it.symbol) })
                assertFalse(labeled.any { it !== marker && label.overlaps(it.bounds) })
                assertEquals(marker.id, pickFacility(markers, label.center, null))
            }
        }
    }

    @Test fun aCardMovesTheSelectedLabelAndSuppressesLabelsForSymbolsBeneathIt() {
        val airport = field.copy(tower = "N", ctaf = "122.8", rightTraffic = listOf("13"))
        val selected = AirportMarker(airport).apply { center = Offset(160f, 180f) }
        val hidden = marker(2, 235f, 280f)
        val markers = listOf(selected, hidden)
        val card = Rect(10f, 225f, 350f, 335f)
        layoutSectionalLabels(markers, viewport, null, selected.id, 11.0, measure)
        assertTrue(selected.bounds.overlaps(card))
        assertFalse(hidden.bounds.isEmpty)
        val lines = selected.block.lines
        layoutSectionalLabels(markers, viewport, null, selected.id, 11.0, measure, card)
        assertTrue(hidden.bounds.isEmpty)
        assertTrue(selected.bounds.bottom < selected.center.y)
        assertEquals(lines, selected.block.lines)
        assertEquals(selected.id, pickFacility(markers, selected.bounds.center, null))
        layoutSectionalLabels(markers, viewport, null, null, 11.0, measure)
        assertFalse(hidden.bounds.isEmpty)
    }

    @Test fun closingTheSheetLetsTheNextTapReachACoincidentAirportUntilTheMapMoves() {
        val first = marker(1, 100f, 140f)
        val second = marker(2, 100f, 140f)
        val markers = listOf(second, first)
        val state = FacilityMapState()
        assertEquals(first.id, state.pick(markers, first.center))
        state.dismissSheet(first.id)
        assertNull(state.selectedId)
        assertEquals(second.id, state.pick(markers, first.center))
        state.dismissSheet(first.id)
        assertEquals(second.id, state.selectedId)
        state.dismissSheet(second.id)
        assertEquals(first.id, state.pick(markers, first.center))
        state.dismissSheet(first.id)
        state.recenter()
        assertEquals(first.id, state.pick(markers, first.center))
    }

    @Test fun identicalCoordinatesCycleBySiteAndPanningClearsOldLabelTargets() {
        val first = marker(1, 100f, 140f)
        val second = marker(2, 100f, 140f)
        val markers = listOf(second, first)
        layoutSectionalLabels(markers, viewport, null, second.id, 11.0, measure)
        assertEquals(first.id, pickFacility(markers, first.center, null))
        assertEquals(second.id, pickFacility(markers, first.center, first.id))
        assertEquals(first.id, pickFacility(markers, first.center, second.id))
        assertEquals(second.id, pickFacility(markers, second.bounds.center, first.id))
        val oldLabel = second.bounds.center
        second.center = Offset(16f, 3f)
        layoutSectionalLabels(listOf(second), viewport, null, null, 11.0, measure)
        assertNull(pickFacility(listOf(second), oldLabel, null))
        assertTrue(second.bounds.isEmpty || second.bounds.left >= 0)
    }

    private fun marker(id: Int, x: Float, y: Float) =
        AirportMarker(field.copy(siteNumber = "${id}A")).apply { center = Offset(x, y) }
}
