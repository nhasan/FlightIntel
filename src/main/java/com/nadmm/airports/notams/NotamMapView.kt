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
import androidx.compose.ui.graphics.toArgb
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapCameraController
import com.nadmm.airports.ui.map.MapContainer
import kotlin.math.cos
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

/** The map owns its overlays. Recomposition, opening a sheet and the live clock leave them alone. */
@SuppressLint("ViewConstructor") // AndroidView supplies the selected notice and camera.
internal class NotamMapView(
    context: Context,
    state: FacilityMapState,
    private val item: NotamItem,
    private val airport: NotamReference?,
    private val stated: StatedReference?,
    private val symbols: NotamSymbolRenderer,
    labels: NotamLabelRenderer,
    private val showNotice: () -> Unit,
) : MapContainer(context) {
    private val annotations = NotamOverlay(map, item, symbols, labels, showNotice)
    private val fit = ArrayList<GeoPoint>()
    private var referencesDrawn = false
    private val camera = MapCameraController(map, state) { zoomTo(map, fit) }

    init {
        map.setVerticalMapRepetitionEnabled(false)
        map.overlays.add(annotations.connector)
        drawNotice()
        map.overlays.add(annotations)
    }

    fun show(resolved: Boolean, named: NotamReference?) {
        val addReferences = resolved && !referencesDrawn
        if (addReferences) {
            referencesDrawn = true
            val references = NotamMapReferences(item.shapes, airport, named, stated)
            annotations.setReferences(references)
            for (reference in references.points) fit += reference.position.geoPoint()
            map.invalidate()
        }
        camera.update(boundsChanged = addReferences)
    }

    /** Keep geographic shapes and their tap listeners in osmdroid, with areas below routes. */
    private fun drawNotice() {
        for (shape in item.shapes.sortedBy { it is NotamShape.Line }) when (shape) {
            is NotamShape.Circle -> {
                val outline = Polygon.pointsAsCircle(shape.center.geoPoint(), shape.radiusNm * METERS_PER_NM)
                map.overlays.add(area(map, outline))
                fit += outline
            }
            is NotamShape.Area -> {
                val corners = shape.corners.map { it.geoPoint() }
                map.overlays.add(area(map, corners))
                fit += corners
            }
            is NotamShape.Line -> {
                val points = shape.points.map { it.geoPoint() }
                map.overlays.add(Polyline(map).apply {
                    setPoints(points)
                    outlinePaint.color = symbols.notice.toArgb()
                    outlinePaint.strokeWidth = symbols.routeWidth
                    // osmdroid multiplies the stroke width by both density and this factor.
                    setDensityMultiplier(NOTAM_TAP_RADIUS_DP / outlinePaint.strokeWidth)
                    setOnClickListener { _, _, _ -> openNotice() }
                    infoWindow = null
                })
                fit += points
            }
            is NotamShape.Point -> fit += shape.position.geoPoint()
        }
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

    private fun area(map: MapView, points: List<GeoPoint>) = Polygon(map).apply {
        setPoints(points)
        outlinePaint.color = symbols.notice.toArgb()
        outlinePaint.strokeWidth = symbols.areaOutline.width
        fillPaint.color = symbols.areaFill.toArgb()
        setOnClickListener { _, _, _ -> openNotice() }
        infoWindow = null
    }

    private fun openNotice(): Boolean {
        showNotice()
        return true
    }

    private companion object {
        const val METERS_PER_NM = 1852.0
        // At least this much around a lone point, so the map doesn't zoom all the way in
        const val MIN_SPAN_NM = 2.0
        // Each side, as a share of what the map fits
        const val MARGIN = 0.15f
        const val ZOOM_PADDING_DP = 48f

        fun NotamPosition.geoPoint() = GeoPoint(latitude, longitude)
    }
}
