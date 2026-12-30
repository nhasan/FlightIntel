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

import com.nadmm.airports.ActivityBase
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapCameraController
import com.nadmm.airports.ui.map.mapBounds
import kotlin.math.log2
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView

/** One renderer for the details tab, the nationwide list and an airport search. */
internal class TfrMapRenderer(private val map: MapView, private val activityBase: ActivityBase) {
    private val density = map.resources.displayMetrics.density
    private var overview: TfrOverviewOverlay? = null
    private var fitRequest = -1
    private var detail: TfrDetailOverlay? = null
    private var detailCamera: MapCameraController? = null

    fun updateDetail(now: Long, focused: TfrArea?) {
        detail?.update(now, focused)
        detailCamera?.update()
    }

    fun updateOverview(state: TfrMapState, selected: TfrHit?, now: Long) {
        val overlay = overview ?: return
        overlay.update(selected, now)
        if (fitRequest == state.fitRequest) return
        fitRequest = state.fitRequest
        if (map.isLaidOut) position(overlay, state.camera)
    }

    private fun position(overlay: TfrOverviewOverlay, camera: TfrCamera?) {
        if (map.width == 0 || map.height == 0) return
        // Recenter in place. Only gestures should save a manual camera or clear the selection.
        map.removeMapListener(overlay)
        map.minZoomLevel = log2(maxOf(map.width, map.height).toDouble() / TileSystem.getTileSize())
        if (camera != null) {
            map.controller.setZoom(camera.zoom)
            map.controller.setCenter(camera.center)
        } else {
            fit(overlay.visiblePoints())
        }
        map.addMapListener(overlay)
    }

    private fun fit(bounds: List<GeoPoint>) {
        val box = mapBounds(bounds) ?: return
        val margin = minOf((32 * density).toInt(), minOf(map.width, map.height) / 4)
        map.zoomToBoundingBox(box, false, margin)
    }

    fun drawOverview(
        rows: List<TfrRow>, center: GeoPoint?, state: TfrMapState, symbols: TfrOverviewRenderer,
    ) {
        val overlay = TfrOverviewOverlay(map, rows, center, state, symbols)
        overview = overlay
        map.overlays.add(overlay)
        map.setVerticalMapRepetitionEnabled(false)
        val tiles = MapView.getTileSystem()
        map.setScrollableAreaLimitLatitude(tiles.maxLatitude, tiles.minLatitude, 0)
        map.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            // The search, filters and offline strip can resize a restored map after its first layout.
            val first = oldRight == oldLeft || oldBottom == oldTop
            val resized = right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop
            if (first || (resized && state.camera == null)) position(overlay, state.camera)
        }
    }

    fun drawDetail(
        row: TfrRow, state: FacilityMapState, symbols: TfrDetailRenderer, onAreas: (List<TfrArea>) -> Unit,
    ) {
        val overlay = TfrDetailOverlay(map, activityBase, row, symbols, onAreas)
        detail = overlay
        map.overlays.add(overlay)
        val bounds = row.shapes.bounds() ?: return
        detailCamera = MapCameraController(map, state) {
            val target = overlay.focused?.let { row.tfr.shapesFor(it).bounds() }
            map.zoomToBoundingBox(target ?: bounds, false, overlay.fitPadding())
        }
    }

    private fun List<TfrShape>.bounds() = mapBounds(distinctBy { it.outlineKey }.flatMap { shape ->
        shape.latitudes.indices.map { GeoPoint(shape.latitudes[it], shape.longitudes[it]) }
    })
}
