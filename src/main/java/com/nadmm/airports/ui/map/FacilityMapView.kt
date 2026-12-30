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

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Point
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CanvasHolder
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.LayoutDirection
import com.nadmm.airports.utils.OsmMaps
import kotlin.math.log2
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

/** The view owns its tiles and drawables. Each source retains only its camera and selected ID. */
@SuppressLint("ViewConstructor") // Created exclusively by AndroidView with a painter and camera.
internal class FacilityMapView<M : FacilityMarker>(
    context: Context, state: FacilityMapState,
    private val painter: FacilityPainter<M>, radius: SearchRadiusRenderer, onAnchor: (Offset) -> Unit,
) : MapContainer(context) {
    private val density = resources.displayMetrics.density
    private val overlay = FacilityOverlay(map, state, painter, radius) { onAnchor(it.copy(x = it.x - paddingLeft)) }
    private val camera: MapCameraController

    init {
        map.setVerticalMapRepetitionEnabled(false)
        val tiles = MapView.getTileSystem()
        map.setScrollableAreaLimitLatitude(tiles.maxLatitude, tiles.minLatitude, 0)
        map.overlays.add(overlay)
        map.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val size = maxOf(map.width, map.height)
            if (size > 0) map.minZoomLevel = log2(size.toDouble() / TileSystem.getTileSize())
        }
        camera = MapCameraController(map, state, selectedPoint = { id ->
            overlay.markers.firstOrNull { it.marker.id == id }?.point
        }) {
            val points = overlay.area?.ring ?: overlay.markers.map { it.point }
            val box = mapBounds(points) ?: return@MapCameraController
            val margin = minOf((32 * density).toInt(), minOf(map.width, map.height) / 4)
            map.zoomToBoundingBox(box, false, margin, 11.0, null)
        }
    }

    fun show(
        markers: List<MappedFacility<M>>, area: MapOrigin?, selected: String?, cardBounds: Rect?,
    ) {
        val changed = overlay.area?.origin != area
        if (changed) overlay.area = area?.let(::FacilitySearchArea)
        val refit = changed || (area == null && !markers.sameLocationsAs(overlay.markers))
        overlay.markers = markers
        overlay.selected = selected
        overlay.cardBounds = cardBounds
        camera.update(boundsChanged = refit)
        map.invalidate()
    }

    override fun release() {
        super.release()
        painter.release()
    }
}

private class FacilityOverlay<M : FacilityMarker>(
    private val map: MapView,
    private val state: FacilityMapState,
    private val painter: FacilityPainter<M>,
    private val radius: SearchRadiusRenderer,
    private val onAnchor: (Offset) -> Unit,
) : Overlay() {
    var area: FacilitySearchArea? = null
    var markers = emptyList<MappedFacility<M>>()
    var selected: String? = null
    var cardBounds: Rect? = null
    private val density = map.resources.displayMetrics.density
    private val holder = CanvasHolder()
    private val scope = CanvasDrawScope()
    private val visible = mutableListOf<M>()
    private val pixel = Point()

    override fun draw(canvas: Canvas, projection: Projection) {
        val safe = OsmMaps.safeArea(map)
        val viewport = Rect(safe.left / density, 0f, safe.right / density, safe.bottom / density)
        visible.clear()
        for (facility in markers) {
            projection.toPixels(facility.point, pixel)
            if (pixel.x !in 0 until map.width || pixel.y !in 0 until map.height) continue
            val marker = facility.marker
            marker.center = Offset(pixel.x / density, pixel.y / density)
            if (marker.id == selected) {
                visible.add(0, marker)
                onAnchor(Offset(pixel.x.toFloat(), pixel.y.toFloat()))
            } else visible.add(marker)
        }
        val search = area
        val originPoint = search?.let {
            projection.toPixels(it.center, pixel)
            Offset(pixel.x / density, pixel.y / density)
        }
        val card = cardBounds?.translate(viewport.topLeft)
        painter.layout(visible, viewport, projection.zoomLevel, originPoint, selected, card)
        // Draw on osmdroid's current projection, including intermediate pan and zoom frames.
        val accelerated = canvas.isHardwareAccelerated
        holder.drawInto(canvas) {
            scope.draw(FacilityMapDensity, LayoutDirection.Ltr, this, viewport.size) {
                val pixelsPerDp = this@FacilityOverlay.density
                scale(pixelsPerDp, Offset.Zero) {
                    if (search != null && originPoint != null) {
                        radius.draw(this, projection, search.ring, originPoint.x, pixelsPerDp)
                    }
                    drawMarkers(originPoint, accelerated)
                }
            }
        }
    }

    private fun DrawScope.drawMarkers(originPoint: Offset?, accelerated: Boolean) {
        if (originPoint != null) {
            drawCircle(Color.White, 7f, originPoint)
            drawCircle(Color(0xff2c4054), 5f, originPoint)
            painter.drawOrigin(this)
        }
        for (i in visible.indices.reversed()) {
            val marker = visible[i]
            painter.draw(this, marker, marker.id == selected, accelerated)
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val id = pickFacility(visible, Offset(e.x / density, e.y / density), selected)
        visible.firstOrNull { it.id == id }?.let { onAnchor(it.center * density) }
        state.selectedId = id
        return true
    }
}
