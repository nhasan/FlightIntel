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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.nadmm.airports.utils.OsmMaps
import kotlin.math.log2
import kotlin.math.roundToInt
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

/** Only lift a covered symbol. The sheet and the tile surface both include the navigation bar. */
internal fun MapViewport.facilitySheetOffset(markerY: Long, southY: Long, offsetY: Int, sheetHeight: Int): Int {
    val height = size.height.toInt()
    val available = height - sheetHeight
    val clearance = (48 * pixelsPerDp).roundToInt()
    if (sheetHeight <= 0 || available < clearance) return 0
    // Leave room for an identifier or wind barb below the symbol on taller maps.
    val margin = minOf(clearance, available / 2)
    // Subtract the shift in the measured projection, which may still be from the previous draw.
    val y = markerY - offsetY
    if (y !in 0L..<height.toLong()) return 0
    // Crossing the Mercator limit would make osmdroid scroll the underlying camera.
    val room = (southY - offsetY - height).coerceAtLeast(0L)
    return (available - margin - y).coerceIn(-room, 0L).toInt()
}

/** The view owns its tiles and drawables. Each source retains only its camera and selected ID. */
@SuppressLint("ViewConstructor") // Created exclusively by AndroidView with a painter and camera.
internal class FacilityMapView<M : FacilityMarker>(
    context: Context, initialViewport: MapViewport, state: FacilityMapState,
    private val painter: FacilityPainter<M>, radius: SearchRadiusRenderer, onAnchor: (Offset) -> Unit,
) : MapContainer(context, initialViewport) {
    private val overlay = FacilityOverlay(this, state, painter, radius, onAnchor)
    private val camera: MapCameraController

    private fun pointFor(id: String) = overlay.markers.firstOrNull { it.marker.id == id }?.point

    init {
        OsmMaps.limitLatitude(this)
        overlays.add(overlay)
        addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            // Fit or restore against the original map before applying the new sheet height.
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) setMapCenterOffset(0, 0)
            val size = maxOf(width, height)
            if (size > 0) minZoomLevel = log2(size.toDouble() / TileSystem.getTileSize())
        }
        camera = MapCameraController(this, state, selectedPoint = ::pointFor) {
            val points = overlay.area?.ring ?: overlay.markers.map { it.point }
            val box = mapBounds(points) ?: return@MapCameraController
            zoomToBoundingBox(box, false, viewport.fitPadding(), 11.0, null)
        }
        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> positionSelection() }
    }

    fun show(
        markers: List<MappedFacility<M>>, area: MapOrigin?, selected: String?, cardBounds: Rect?, sheetSize: IntSize,
    ) {
        val changed = overlay.area?.origin != area
        if (changed) overlay.area = area?.let(::FacilitySearchArea)
        val refit = changed || (area == null && !markers.sameLocationsAs(overlay.markers))
        overlay.markers = markers
        overlay.selected = selected
        overlay.cardBounds = cardBounds
        overlay.sheetSize = sheetSize
        if (refit && mapCenterOffsetY != 0) setMapCenterOffset(0, 0)
        camera.update(boundsChanged = refit)
        positionSelection()
        invalidate()
    }

    private fun positionSelection() {
        val sheet = overlay.sheetSize
        val point = if (sheet.height > 0 && width > 0 && height > 0) overlay.selected?.let(::pointFor) else null
        val shift = if (point == null) 0 else with(projection) {
            val side = (width - sheet.width) / 2
            val x = toPixels(point, null).x
            if (x < side || x > width - side) 0 else viewport.facilitySheetOffset(
                getLongPixelYFromLatitude(point.latitude), getLongPixelYFromLatitude(MapView.getTileSystem().minLatitude),
                screenCenterY - height / 2, sheet.height,
            )
        }
        if (mapCenterOffsetY != shift) {
            setMapCenterOffset(0, shift)
            invalidate()
        }
    }

    override fun release() {
        super.release()
        painter.release()
    }
}

private class FacilityOverlay<M : FacilityMarker>(
    private val map: MapContainer,
    private val state: FacilityMapState,
    private val painter: FacilityPainter<M>,
    private val radius: SearchRadiusRenderer,
    private val onAnchor: (Offset) -> Unit,
) : Overlay() {
    var area: FacilitySearchArea? = null
    var markers = emptyList<MappedFacility<M>>()
    var selected: String? = null
    var cardBounds: Rect? = null
    var sheetSize = IntSize.Zero
    private val holder = CanvasHolder()
    private val scope = CanvasDrawScope()
    private val visible = mutableListOf<M>()
    private val pixel = Point()

    override fun draw(canvas: Canvas, projection: Projection) {
        val viewport = map.viewport
        val pixelsPerDp = viewport.pixelsPerDp
        visible.clear()
        var showOriginDot = true
        for (facility in markers) {
            projection.toPixels(facility.point, pixel)
            if (pixel.x !in 0 until map.width || pixel.y !in 0 until map.height) continue
            val marker = facility.marker
            if (marker.replacesOriginDot) showOriginDot = false
            marker.center = Offset(pixel.x / pixelsPerDp, pixel.y / pixelsPerDp)
            if (marker.id == selected) {
                visible.add(0, marker)
                onAnchor(Offset(pixel.x.toFloat(), pixel.y.toFloat()))
            } else visible.add(marker)
        }
        val search = area
        val originPoint = search?.let {
            projection.toPixels(it.center, pixel)
            Offset(pixel.x / pixelsPerDp, pixel.y / pixelsPerDp)
        }
        // The radius ring still needs the projected center when a symbol replaces the dot.
        val dot = originPoint.takeIf { showOriginDot }
        val card = cardBounds?.let(viewport::cardOnMap) ?: viewport.sheetBounds(sheetSize)
        painter.layout(visible, viewport.safeDp, projection.zoomLevel, dot, selected, card)
        // Draw on osmdroid's current projection, including intermediate pan and zoom frames.
        val accelerated = canvas.isHardwareAccelerated
        holder.drawInto(canvas) {
            scope.draw(FacilityMapDensity, LayoutDirection.Ltr, this, viewport.safeDp.size) {
                scale(pixelsPerDp, Offset.Zero) {
                    if (search != null && originPoint != null) {
                        radius.draw(this, projection, search.ring, originPoint.x, pixelsPerDp)
                    }
                    drawMarkers(dot, accelerated)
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
        val pixelsPerDp = map.viewport.pixelsPerDp
        val id = state.pick(visible, Offset(e.x / pixelsPerDp, e.y / pixelsPerDp))
        visible.firstOrNull { it.id == id }?.let { onAnchor(it.center * pixelsPerDp) }
        return true
    }
}
