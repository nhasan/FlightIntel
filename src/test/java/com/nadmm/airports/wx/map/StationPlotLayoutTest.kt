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

package com.nadmm.airports.wx.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapCamera
import com.nadmm.airports.ui.map.mapActionBounds
import com.nadmm.airports.ui.map.pickFacility
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.WeatherRow
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.metar.StationReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.GeoPoint

class StationPlotLayoutTest {
    private val viewport = Rect(0f, 0f, 400f, 600f)
    private val station = WeatherStation("KABC", "", "", "ASOS", 500, "", "", 15f,
        latitude = 37.0, longitude = -122.0)
    private val report = StationReport(Metar(windDirDegrees = 90, windSpeedKnots = 10), ReportStatus.AVAILABLE)

    private fun marker(id: String, x: Float, y: Float) =
        PlotMarker(StationPlot(WeatherRow(station.copy(id = id), report), 0)).apply { center = Offset(x, y) }

    @Test fun detailChangesExactlyAtThePublishedZoomThresholds() {
        val marker = marker("KABC", 200f, 200f)
        val levels = listOf(
            6.99 to PlotDetail.SYMBOL, 7.0 to PlotDetail.IDENTIFIED,
            9.49 to PlotDetail.IDENTIFIED, 9.5 to PlotDetail.FULL, 6.99 to PlotDetail.SYMBOL,
        )
        for ([zoom, expected] in levels) {
            layoutPlots(listOf(marker), viewport, zoom)
            assertEquals(expected, marker.detail)
            assertEquals(Rect(189.5f, 189.5f, 210.5f, 210.5f), marker.footprint(PlotDetail.SYMBOL))
        }
    }

    @Test fun windBoundsFollowTrueDirectionAndIncludeTheOutermostFeatherAndHalo() {
        fun bounds(direction: Int, speed: Int): Rect {
            val metar = Metar(windDirDegrees = direction, windSpeedKnots = speed)
            val row = WeatherRow(station, StationReport(metar, ReportStatus.AVAILABLE))
            return PlotMarker(StationPlot(row, 0)).footprint(PlotDetail.WIND)
        }
        // The full feather extends 4.2 dp beyond the staff. A 2.4 dp halo surrounds the path.
        val reach = (32f + 4.2f + 2.4f) * PlotMarker.COMPACT_SCALE
        assertEquals(-reach, bounds(360, 10).top, .001f)
        assertEquals(reach, bounds(90, 10).right, .001f)
        assertEquals(reach, bounds(180, 10).bottom, .001f)
        assertEquals(-reach, bounds(270, 10).left, .001f)
        val northEast = bounds(45, 125)
        assertTrue(northEast.right > -northEast.top)
        assertEquals(-northEast.right, bounds(225, 125).left, .001f)
        assertEquals(northEast.right, bounds(135, 125).bottom, .001f)
        assertEquals(-northEast.right, bounds(315, 125).top, .001f)
        assertTrue(bounds(90, 5).right < reach)
        assertEquals(Rect(Offset.Zero, 14f), bounds(0, 0))
        assertEquals(Rect(Offset.Zero, 14f), bounds(0, 10))
    }

    @Test fun zoomAddsDetailWithoutResizingOrMovingTheSkySymbol() {
        val plot = marker("KAAA", 200f, 200f)
        val markers = listOf(plot)
        layoutPlots(markers, viewport, 5.0)
        assertEquals(PlotDetail.SYMBOL, plot.detail)
        // 18 dp sky cover plus a 1.5 dp halo on each side.
        val symbol = Rect(189.5f, 189.5f, 210.5f, 210.5f)
        assertEquals(symbol, plot.bounds)
        layoutPlots(markers, viewport, 8.5)
        assertEquals(PlotDetail.IDENTIFIED, plot.detail)
        layoutPlots(markers, viewport, 11.0)
        assertEquals(PlotDetail.FULL, plot.detail)
        assertEquals(symbol, plot.footprint(PlotDetail.SYMBOL))
        assertEquals(Offset(200f, 200f), plot.center)
        assertEquals("KAAA", pickFacility(markers, Offset(260f, 218f), null))
        assertNull(pickFacility(markers, Offset(20f, 20f), null))
    }

    @Test fun panningMovesTheTapTargetAndPreservesTheLocalPlotOriginUntilDetailChanges() {
        val plot = marker("KAAA", 94f, 100f)
        val visible = listOf(plot)
        layoutPlots(visible, viewport, 11.0)
        assertEquals(PlotDetail.FULL, plot.detail)
        val origin = plot.center - plot.bounds.topLeft
        val oldTap = plot.center + Offset(60f, 18f)
        assertEquals(plot.id, pickFacility(visible, oldTap, null))

        val pan = Offset(122.5f, 135.25f)
        plot.center += pan
        layoutPlots(visible, viewport, 11.0)
        assertEquals(PlotDetail.FULL, plot.detail)
        assertEquals(origin, plot.center - plot.bounds.topLeft)
        assertNull(pickFacility(visible, oldTap, null))
        assertEquals(plot.id, pickFacility(visible, oldTap + pan, null))

        layoutPlots(visible, viewport, 6.0)
        assertEquals(PlotDetail.SYMBOL, plot.detail)
        assertNull(pickFacility(visible, oldTap + pan, null))
        assertEquals(plot.id, pickFacility(visible, plot.center, null))
    }

    @Test fun plotsAndAirportIdentifiersLeaveTheScaleAndCreditClear() {
        val plot = marker("KAAA", 150f, viewport.bottom - 62f)
        val visible = listOf(plot)
        layoutPlots(visible, viewport, 8.0)
        assertTrue(plot.detail < PlotDetail.IDENTIFIED)
        assertEquals(plot.id, pickFacility(visible, plot.center, null))

        val origin = Offset(210f, viewport.bottom - 70f)
        val label = checkNotNull(airportLabel("39N", origin, emptyList(), viewport, false, null))
        assertTrue(label.bottom < origin.y)
    }

    @Test fun anOnFieldStationKeepsItsFullSizeAndIdentificationAppearsOnlyOnce() {
        val station = marker("KAAA", 200f, 300f)
        val visible = listOf(station)
        val center = station.center
        layoutPlots(visible, viewport, 5.0, airport = center)
        val label = requireNotNull(airportLabel("KAAA", center, visible, viewport, false, null))
        assertFalse(label.overlaps(station.bounds))
        assertEquals(21f, station.bounds.width)
        layoutPlots(visible, viewport, 8.5, airport = center)
        assertEquals(PlotDetail.IDENTIFIED, station.detail)
        assertNull(airportLabel("KAAA", center, visible, viewport, false, null))
        val other = requireNotNull(airportLabel("39N", center, visible, viewport, false, null))
        assertFalse(other.overlaps(station.bounds))
    }

    @Test fun airportMarkerAndLabelStayClearOfWindCardControlsAndClippedEdges() {
        val station = marker("KBBB", 200f, 300f)
        val visible = listOf(station)
        // A compact wind barb can fit even when the full model would obscure the airport.
        val tip = station.footprint(PlotDetail.WIND).right
        layoutPlots(visible, viewport, 11.0, airport = Offset(tip + 9f, station.center.y))
        assertEquals(PlotDetail.IDENTIFIED, station.detail)
        val center = Offset(tip + 4f, station.center.y)
        layoutPlots(visible, viewport, 11.0, airport = center)
        assertEquals(PlotDetail.SYMBOL, station.detail)
        val card = Rect(110f, 310f, 330f, 480f)
        val label = requireNotNull(airportLabel("39N", center, visible, viewport, true, card))
        assertFalse(label.overlaps(card))
        assertFalse(label.overlaps(station.bounds))
        assertFalse(label.overlaps(mapActionBounds(viewport, true)))
        assertNull(airportLabel("39N", center, visible, viewport, true, viewport))
        assertNull(airportLabel("39N", Offset(-3f, 120f), visible, viewport, false, null))
    }

    @Test fun hideLabelsThenWindWhenTheyWouldCoverAnotherSkySymbol() {
        val station = marker("KAAA", 200f, 200f)
        val other = marker("KBBB", 200f, 239f)
        val markers = listOf(station, other)
        // The identifier below the station would overlap the other disc, but the east wind fits.
        layoutPlots(markers, viewport, 8.5)
        assertEquals(PlotDetail.WIND, station.detail)
        assertFalse(station.bounds.overlaps(other.bounds))

        // Even the short barb would touch the other disc's halo here.
        other.center = Offset(240f, 200f)
        layoutPlots(markers, viewport, 11.0)
        assertEquals(PlotDetail.SYMBOL, station.detail)
        assertEquals(Rect(189.5f, 189.5f, 210.5f, 210.5f), station.bounds)
        assertFalse(station.bounds.overlaps(other.bounds))

        other.center = Offset(310f, 200f)
        layoutPlots(markers, viewport, 11.0)
        assertEquals(PlotDetail.FULL, station.detail)
    }

    @Test fun nearbySkySymbolsAndScreenEdgesTakePriorityOverLabels() {
        val first = marker("KAAA", 200f, 200f)
        val second = marker("KBBB", 235f, 200f)
        val edge = marker("KCCC", 385f, 500f)
        val markers = listOf(first, second, edge)
        layoutPlots(markers, viewport, 11.0)
        assertEquals(PlotDetail.SYMBOL, first.detail)
        assertEquals(PlotDetail.SYMBOL, edge.detail)
        assertFalse(first.bounds.overlaps(second.bounds))
        assertEquals("KAAA", pickFacility(markers, Offset(209f, 200f), null))
        assertEquals("KBBB", pickFacility(markers, Offset(234f, 200f), "KAAA"))
    }

    @Test fun mapButtonsLeaveRoomForTheScaleAndPreventLabelsFromExpandingUnderThem() {
        val station = marker("KAAA", 300f, 510f)
        val actions = mapActionBounds(viewport)
        assertEquals(Rect(340f, 362f, 388f, 562f), actions)
        layoutPlots(listOf(station), viewport, 11.0)
        assertEquals(PlotDetail.IDENTIFIED, station.detail)
        assertFalse(station.bounds.overlaps(actions))
        station.center = Offset(300f, 400f)
        layoutPlots(listOf(station), viewport, 11.0)
        assertEquals(PlotDetail.IDENTIFIED, station.detail)
        assertFalse(station.bounds.overlaps(actions))
        layoutPlots(listOf(station), viewport, 11.0, popup = true)
        assertEquals(PlotDetail.FULL, station.detail)
        assertFalse(station.bounds.overlaps(mapActionBounds(viewport, popup = true)))
        station.center = Offset(300f, 300f)
        layoutPlots(listOf(station), viewport, 11.0)
        assertEquals(PlotDetail.FULL, station.detail)
    }

    @Test fun weatherCardAndScaleLeaveTheSkySymbolAtItsOriginalSize() {
        val station = marker("KAAA", 200f, 200f)
        val card = Rect(217f, 100f, 390f, 320f)
        layoutPlots(listOf(station), viewport, 11.0, popup = true, card = card)
        assertEquals(PlotDetail.SYMBOL, station.detail)
        assertEquals(Rect(189.5f, 189.5f, 210.5f, 210.5f), station.bounds)
        station.center = Offset(200f, 570f)
        layoutPlots(listOf(station), viewport, 11.0)
        assertEquals(PlotDetail.SYMBOL, station.detail)
        assertEquals(Rect(189.5f, 559.5f, 210.5f, 580.5f), station.bounds)
    }

    @Test fun coincidentStationsCanAllBeReachedEvenWhenSelectionChangesTheirDrawOrder() {
        val a = marker("KAAA", 200f, 300f)
        val b = marker("KBBB", 200f, 300f)
        assertEquals("KAAA", pickFacility(listOf(b, a), a.center, null))
        assertEquals("KBBB", pickFacility(listOf(a, b), a.center, "KAAA"))
        assertEquals("KAAA", pickFacility(listOf(b, a), a.center, "KBBB"))
        assertNull(pickFacility(emptyList(), a.center, null))
    }

    @Test fun searchedStationIsOnTopAndPickedFirstAtSharedCoordinates() {
        val stations = listOf(
            WeatherRow(station.copy(id = "CWTQ"), report),
            WeatherRow(station.copy(id = "CYUL", isSearchOrigin = true), null),
        )
        val markers = stationPlots(stations, 0).map { it.marker.apply { center = Offset(150f, 200f) } }
        val center = markers.first().center
        assertEquals("CYUL", markers.first().plot.id)
        assertEquals("CYUL", pickFacility(markers.reversed(), center, null))
        assertEquals("CWTQ", pickFacility(markers, center, "CYUL"))
        assertEquals("CYUL", pickFacility(markers.reversed(), center, "CWTQ"))
        val map = FacilityMapState()
        assertEquals("CYUL", map.pick(markers, center))
        map.dismissSheet("CYUL")
        assertEquals("CWTQ", map.pick(markers.reversed(), center))
        map.dismissSheet("CWTQ")
        assertNull(map.pick(markers, Offset.Zero))
        assertEquals("CYUL", map.pick(markers, center))
    }

    @Test fun onlyMappableCoordinatesArePlottedAndMissingReportsRemainSelectable() {
        val rows = listOf(
            WeatherRow(station, null),
            WeatherRow(station.copy(id = "BAD", longitude = Double.NaN), report),
            WeatherRow(station.copy(id = "NONE", latitude = null), report),
            WeatherRow(station.copy(id = "EAST", longitude = 178.0), report),
        )
        val plots = stationPlots(rows, 0)
        assertEquals(setOf("KABC", "EAST"), plots.map { it.marker.plot.id }.toSet())
        assertEquals(plots.map { it.point }, stationPlots(rows.reversed(), 0).map { it.point })
        assertNull(plots.first { it.marker.plot.id == "KABC" }.marker.plot.sky)
    }

    @Test fun recenterClearsSelectionAndCameraOnlyForThatSource() {
        val nearby = FacilityMapState()
        val favorites = FacilityMapState()
        for (state in listOf(nearby, favorites)) {
            state.selectedId = "KABC"
            state.camera = MapCamera(GeoPoint(37.0, -122.0), 8.0)
        }
        nearby.recenter()
        assertNull(nearby.selectedId)
        assertNull(nearby.camera)
        assertEquals(1, nearby.fitRequest)
        assertEquals("KABC", favorites.selectedId)
        assertNotNull(favorites.camera)
        assertEquals(0, favorites.fitRequest)
    }
}
