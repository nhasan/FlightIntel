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
    private val field = AirportListDataModel(
        siteNumber = "123A", icao = "KZZZ", faa = "ZZZ", name = "Alpine", city = "Example",
        state = "CA", use = "PU", tower = "Y", status = "O", elevation = 321f,
        ctaf = "", unicom = "", fuel = "100LL", latitude = 37.45, longitude = -122.11,
        longestRunway = AirportRunway("13/31", 2441, 142),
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

    @Test fun onlyOperatingRunwaysGetAnAxis() {
        assertEquals(142, AirportMarker(field).heading)
        assertNull(AirportMarker(field.copy(longestRunway = AirportRunway("13/31", 2441))).heading)
        val pad = AirportMarker(field.copy(siteNumber = "123H"))
        assertTrue(pad.heliport)
        assertNull(pad.heading)
        for (status in listOf("CI", "CP")) {
            val closed = AirportMarker(field.copy(status = status))
            assertTrue(closed.closed)
            assertNull(closed.heading)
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
        assertEquals(listOf("KZZZ"), lines(6.0))
        assertEquals(listOf("KZZZ", "321 – 24"), lines(8.0))
        assertEquals(listOf("KZZZ", "122.9 Ⓒ", "321 – 24"), lines(9.0))
        assertEquals(listOf("ALPINE (KZZZ)", "321 – 24", "122.9 Ⓒ", "RP 31"), lines(11.0))
        val lastLine = Offset(marker.bounds.center.x, marker.bounds.bottom - 7f)
        assertEquals(marker.id, pickFacility(markers, lastLine, null))
        assertEquals(listOf("KZZZ"), lines(6.0))
        assertNull(pickFacility(markers, lastLine, null))
    }

    @Test fun shortHeadingKeepsTheDataWhenTheFullNameIsTooWide() {
        val airport = field.copy(
            name = "Albertville Rgnl/Thomas J Brumlik Fld", tower = "N", rightTraffic = listOf("13"),
        )
        val marker = AirportMarker(airport).apply { center = Offset(65f, 125f) }
        layoutSectionalLabels(listOf(marker), Rect(0f, 0f, 150f, 260f), null, null, 11.0, measure)
        assertEquals(listOf("KZZZ", "321 – 24", "RP 13"), marker.block.lines)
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
