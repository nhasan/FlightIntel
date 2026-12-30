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

package com.nadmm.airports.afd.navaid.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.nadmm.airports.afd.AirportPosition
import com.nadmm.airports.afd.navaid.Navaid
import com.nadmm.airports.ui.map.layoutSectionalLabels
import com.nadmm.airports.ui.map.pickFacility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavaidMarkerTest {
    private val station = Navaid(
        1L, "ARD", "VOR/DME", "Yardley", 40.2533425, -74.9076125,
        "108.20 MHz", "19X", AirportPosition(4.5449f, 264f), 82,
    )
    private val viewport = Rect(0f, 0f, 360f, 480f)
    private val measure: (List<String>) -> Float = { lines -> lines.maxOf { it.length } * 7f }

    @Test fun plotOrderAndPopupIdentityIgnoreListSortAndSharedIdentifiers() {
        val duplicate = station.copy(rowId = 2, name = "Second", latitude = 40.2)
        val rows = listOf(station, duplicate, station.copy(rowId = 3, latitude = Double.NaN))
        assertEquals(listOf("1", "2"), navaidMarkers(rows).map { it.marker.id })
        assertEquals(listOf(station, duplicate), navaidMarkers(rows.reversed()).map { it.marker.navaid })
        val markers = navaidMarkers(rows).map { it.marker.apply { center = Offset(180f, 200f) } }
        assertEquals("1", pickFacility(markers, markers.first().center, null))
        assertEquals("2", pickFacility(markers, markers.first().center, "1"))
        assertNull(pickFacility(markers, Offset.Zero, "2"))
    }

    @Test fun zoomRevealsTuningNameAndMorseWithoutBlockingPopupOrControls() {
        val marker = NavaidMarker(station).apply { center = Offset(170f, 220f) }
        fun lines(zoom: Double, card: Rect? = null): List<String> {
            layoutSectionalLabels(listOf(marker), viewport, Offset(90f, 180f), null, zoom, measure, card)
            assertFalse(marker.bounds.overlaps(marker.symbol))
            assertEquals(marker.id, pickFacility(listOf(marker), marker.bounds.center, null))
            return marker.block.lines
        }
        assertEquals(listOf("ARD"), lines(6.0))
        assertEquals(listOf("ARD", "108.20"), lines(7.0))
        assertEquals(listOf("ARD", "108.20", "YARDLEY"), lines(8.0))
        val popup = Rect(10f, 250f, 350f, 355f)
        assertEquals(listOf("ARD", "108.20", "YARDLEY", station.morse), lines(11.0, popup))
        assertFalse(marker.bounds.overlaps(popup))
    }

    @Test fun matchingIdentifiersKeepSeparateSymbolsAndTappableLabelsAcrossZoomChanges() {
        val vor = NavaidMarker(station.copy(ident = "SFO", name = "San Francisco", frequency = "115.80 MHz"))
        val vot = NavaidMarker(vor.navaid.copy(rowId = 2, type = "VOT", frequency = "111.00 MHz", channel = null))
        vor.center = Offset(170.25f, 200.5f)
        vot.center = vor.center + Offset(4f, 0f)
        val markers = listOf(vor, vot)
        fun layout(zoom: Double) = layoutSectionalLabels(markers, viewport, null, null, zoom, measure)

        layout(10.0)
        assertEquals("1", pickFacility(markers, vor.center, null))
        assertEquals("2", pickFacility(markers, vor.center, "1"))
        assertEquals("1", pickFacility(markers, vot.center, "2"))
        assertEquals(listOf("SFO VOT", "111.00", "SAN FRANCISCO"), vot.visibleBlock?.lines)
        assertEquals("2", pickFacility(markers, vot.bounds.center, "1"))
        assertEquals(vor.navaid.morse, vor.visibleBlock?.lines?.last())
        val morse = Offset(vor.bounds.center.x, vor.bounds.bottom - 7f)
        assertEquals("1", pickFacility(markers, morse, "2"))

        layout(9.999)
        assertNull(pickFacility(markers, morse, null))
        assertEquals(listOf("SFO", "115.80", "SAN FRANCISCO"), vor.visibleBlock?.lines)
        layout(7.999)
        assertEquals(listOf("SFO", "115.80"), vor.visibleBlock?.lines)
        layout(6.999)
        assertEquals(listOf("SFO"), vor.visibleBlock?.lines)
        assertEquals(listOf("SFO"), vot.visibleBlock?.lines)
    }

    @Test fun specialFacilitiesHaveAppropriateLabels() {
        val channel = NavaidMarker(station.copy(type = "TACAN", frequency = null))
        assertEquals(NavaidSymbol.TACAN, channel.kind)
        assertEquals(listOf("ARD", "Ch 19X"), channel.details.last().lines)
        val test = NavaidMarker(station.copy(type = "VOT", ident = "PHL", channel = null))
        assertTrue(test.details.all { it.lines.first() == "PHL VOT" })
        assertTrue(test.details.none { it.lines.any { line -> "•" in line } })
        assertEquals(NavaidSymbol.NDB, NavaidSymbol.forType("MARINE NDB"))
        assertEquals(NavaidSymbol.NDB_DME, NavaidSymbol.forType("NDB/DME"))
        assertEquals(NavaidSymbol.MARKER, NavaidSymbol.forType("FAN MARKER"))
        assertEquals(NavaidSymbol.OTHER, NavaidSymbol.forType("UNKNOWN"))
    }
}
