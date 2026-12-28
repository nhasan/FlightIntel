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

import com.nadmm.airports.utils.longitudeBounds
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

/** Use the shorter longitude interval even when the points straddle the date line. */
internal fun mapBounds(points: List<GeoPoint>): BoundingBox? {
    if (points.isEmpty()) return null
    val [west, east] = longitudeBounds(points.map { it.longitude })
    return BoundingBox(points.maxOf { it.latitude }, east, points.minOf { it.latitude }, west)
}

/** Fit the content until the first gesture. Reuse a manual camera on rotation and return. */
internal class MapCameraController(
    private val map: MapView,
    private val state: FacilityMapState,
    private val selectedPoint: (String) -> GeoPoint? = { null },
    private val fit: () -> Unit,
) : MapListener {
    private var request = state.fitRequest

    init {
        map.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) position()
        }
    }

    fun update(boundsChanged: Boolean = false) {
        val refit = boundsChanged && state.camera == null
        if (request == state.fitRequest && !refit) return
        request = state.fitRequest
        position()
    }

    private fun position() {
        if (map.width == 0 || map.height == 0) return
        // Fitting and restoring also produce scroll and zoom events.
        map.removeMapListener(this)
        val camera = state.camera
        if (camera == null) fit() else {
            map.controller.setZoom(camera.zoom)
            map.controller.setCenter(camera.center)
        }
        // A shorter window after rotation can put the selected marker off screen.
        val point = state.selectedId?.let(selectedPoint)
        if (point != null && !map.boundingBox.contains(point)) map.controller.setCenter(point)
        map.addMapListener(this)
    }

    override fun onScroll(event: ScrollEvent?) = moved()
    override fun onZoom(event: ZoomEvent?) = moved()

    private fun moved(): Boolean {
        state.selectedId = null
        state.camera = MapCamera(GeoPoint(map.mapCenter), map.zoomLevelDouble)
        return false
    }
}
