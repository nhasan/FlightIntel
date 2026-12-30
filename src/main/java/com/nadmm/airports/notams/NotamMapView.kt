/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import android.annotation.SuppressLint
import android.content.Context
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapCameraController
import com.nadmm.airports.ui.map.MapContainer
import kotlin.math.cos
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

/** The map owns its overlays. Recomposition, opening a sheet and the live clock leave them alone. */
@SuppressLint("ViewConstructor") // AndroidView supplies the selected notice and camera.
internal class NotamMapView(
    context: Context,
    state: FacilityMapState,
    private val item: NotamItem,
    private val airport: NotamReference?,
    private val stated: StatedReference?,
    symbols: NotamSymbolRenderer,
    labels: NotamLabelRenderer,
    showNotice: () -> Unit,
) : MapContainer(context) {
    private val overlay = NotamOverlay(map, item, symbols, labels, showNotice)
    private val fit = overlay.geometry.fit.toMutableList()
    private var referencesDrawn = false
    private val camera = MapCameraController(map, state) { zoomTo(map, fit) }

    init {
        map.setVerticalMapRepetitionEnabled(false)
        map.overlays.add(overlay)
    }

    fun show(resolved: Boolean, named: NotamReference?) {
        val addReferences = resolved && !referencesDrawn
        if (addReferences) {
            referencesDrawn = true
            val references = NotamMapReferences(item.shapes, airport, named, stated)
            overlay.setReferences(references)
            for (reference in references.points) fit += reference.position.geoPoint()
            map.invalidate()
        }
        camera.update(boundsChanged = addReferences)
    }

    /** Fit the NOTAM and the reference points actually drawn on the map. */
    private fun zoomTo(map: MapView, fit: List<GeoPoint>) {
        if (fit.isEmpty()) return
        val north = fit.maxOf { it.latitude }
        val south = fit.minOf { it.latitude }
        val center = (north + south) / 2
        val minDegrees = MIN_SPAN_NM / 60
        val halfLat = maxOf(north - south, minDegrees) / 2
        val scale = cos(Math.toRadians(center)).coerceAtLeast(0.01)
        val [west, east] = NotamGeometry.mapLongitudes(fit.map { it.longitude }, minDegrees / scale)
        val box = BoundingBox(center + halfLat, east, center - halfLat, west).increaseByScale(1 + 2 * MARGIN)
        val padding = minOf((ZOOM_PADDING_DP * resources.displayMetrics.density).toInt(), minOf(map.width, map.height) / 4)
        map.zoomToBoundingBox(box, false, padding)
    }

    private companion object {
        // At least this much around a lone point, so the map doesn't zoom all the way in
        const val MIN_SPAN_NM = 2.0
        // Each side, as a share of what the map fits
        const val MARGIN = 0.15f
        const val ZOOM_PADDING_DP = 48f
    }
}
