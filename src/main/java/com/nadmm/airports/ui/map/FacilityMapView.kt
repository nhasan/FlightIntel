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
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Point
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.withScale
import androidx.core.view.doOnLayout
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.nadmm.airports.R
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.OsmMaps
import com.nadmm.airports.utils.longitudeBounds
import kotlin.math.log2
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline

@Composable
internal fun <M : FacilityMarker> FacilityMapTiles(
    state: FacilityMapState, markers: List<MappedFacility<M>>, origin: MapOrigin?, selected: String?,
    cardBounds: Rect?, painter: (Context) -> FacilityPainter<M>,
    onAnchor: (Offset) -> Unit, onOfflineHeight: (Int) -> Unit,
) {
    val owner = rememberLifecycleOwner()
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            OsmMaps.configure(context)
            FacilityMapView(context, owner, state, painter(context), onAnchor, onOfflineHeight)
        },
        update = { it.show(markers, origin, selected, state.fitRequest, cardBounds) },
    )
}

/** The view owns its tiles and drawables. Each source retains only its camera and selected ID. */
@SuppressLint("ViewConstructor") // Created exclusively by AndroidView with the page's lifecycle and camera.
private class FacilityMapView<M : FacilityMarker>(
    context: Context, owner: LifecycleOwner, private val state: FacilityMapState,
    painter: FacilityPainter<M>, onAnchor: (Offset) -> Unit, onOfflineHeight: (Int) -> Unit,
) : FrameLayout(context), MapListener {
    private val density = resources.displayMetrics.density
    private val map = MapView(context)
    private val overlay = FacilityOverlay(map, state, painter) { onAnchor(it.copy(x = it.x - paddingLeft)) }
    private val ring = Polyline(map).apply {
        outlinePaint.color = ContextCompat.getColor(context, R.color.dashed_line)
        outlinePaint.strokeWidth = 2 * density
        outlinePaint.pathEffect = DashPathEffect(floatArrayOf(7 * density, 5 * density), 0f)
        infoWindow = null
    }
    private var radiusPoints = emptyList<GeoPoint>()
    private var origin: MapOrigin? = null
    private var request = -1
    private var positioning = false

    init {
        addView(map)
        OsmMaps.setUp(map)
        map.setVerticalMapRepetitionEnabled(false)
        val tiles = MapView.getTileSystem()
        map.setScrollableAreaLimitLatitude(tiles.maxLatitude, tiles.minLatitude, 0)
        map.overlays.add(ring)
        map.overlays.add(overlay)
        OsmMaps.addScaleAndAttribution(map)
        OsmMaps.showWhenOffline(map, owner)
        map.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ -> onOfflineHeight(top) }
        owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) = map.onResume()
            override fun onPause(owner: LifecycleOwner) = map.onPause()
            override fun onDestroy(owner: LifecycleOwner) {
                map.removeMapListener(this@FacilityMapView)
                map.onDetach()
            }
        })
    }

    fun show(
        markers: List<MappedFacility<M>>, area: MapOrigin?, selected: String?, fitRequest: Int, cardBounds: Rect?,
    ) {
        val first = request == -1
        val changed = origin != area
        if (changed) {
            origin = area
            overlay.origin = area?.let { GeoPoint(it.latitude, it.longitude) }
            radiusPoints = if (area == null) emptyList() else {
                val center = GeoPoint(area.latitude, area.longitude)
                val radius = area.radiusNm * GeoUtils.METERS_PER_NAUTICAL_MILE.toDouble()
                (0..360 step 3).map { center.destinationPoint(radius, it.toDouble()) }
            }
            ring.setPoints(radiusPoints)
        }
        if (selected != overlay.selected) {
            // Keep the temporary zoom buttons out from under a translucent popup card.
            val visibility = if (selected == null) {
                CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT
            } else CustomZoomButtonsController.Visibility.NEVER
            map.zoomController.setVisibility(visibility)
        }
        val refit = state.camera == null && (changed || (area == null && !markers.sameLocationsAs(overlay.markers)))
        overlay.markers = markers
        overlay.selected = selected
        overlay.cardBounds = cardBounds
        if (request != fitRequest || refit) {
            request = fitRequest
            map.doOnLayout {
                position()
                if (first) map.addMapListener(this)
            }
        }
        map.invalidate()
    }

    private fun position() {
        if (map.width <= 0 || map.height <= 0) return
        positioning = true
        try {
            map.minZoomLevel = log2(maxOf(map.width, map.height).toDouble() / TileSystem.getTileSize())
            val camera = state.camera
            if (camera == null) {
                val points = radiusPoints.ifEmpty { overlay.markers.map { it.point } }
                val [west, east] = longitudeBounds(points.map { it.longitude })
                val box = BoundingBox(points.maxOf { it.latitude }, east, points.minOf { it.latitude }, west)
                val margin = minOf((32 * density).toInt(), minOf(map.width, map.height) / 4)
                map.zoomToBoundingBox(box, false, margin, 11.0, null)
            } else {
                map.controller.setZoom(camera.zoom)
                map.controller.setCenter(camera.center)
            }
            // Rotation can leave a selected marker off the short side of the map.
            val point = overlay.markers.firstOrNull { it.marker.id == overlay.selected }?.point
            if (point != null && !map.boundingBox.contains(point)) map.controller.setCenter(point)
        } finally {
            positioning = false
        }
    }

    override fun onScroll(event: ScrollEvent?) = moved()
    override fun onZoom(event: ZoomEvent?) = moved()

    private fun moved(): Boolean {
        if (!positioning && map.width > 0 && map.height > 0) {
            state.selectedId = null
            state.camera = MapCamera(GeoPoint(map.mapCenter), map.zoomLevelDouble)
        }
        return false
    }
}

private class FacilityOverlay<M : FacilityMarker>(
    private val map: MapView,
    private val state: FacilityMapState,
    private val painter: FacilityPainter<M>,
    private val onAnchor: (Offset) -> Unit,
) : Overlay() {
    var origin: GeoPoint? = null
    var markers = emptyList<MappedFacility<M>>()
    var selected: String? = null
    var cardBounds: Rect? = null
    private val density = map.resources.displayMetrics.density
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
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
        val center = origin?.let {
            projection.toPixels(it, pixel)
            Offset(pixel.x / density, pixel.y / density)
        }
        val card = cardBounds?.translate(viewport.topLeft)
        painter.layout(visible, viewport, projection.zoomLevel, center, selected, card)
        canvas.withScale(density, density) {
            if (center != null) {
                dot.color = Color.WHITE
                drawCircle(center.x, center.y, 7f, dot)
                dot.color = 0xff2c4054.toInt()
                drawCircle(center.x, center.y, 5f, dot)
            }
            for (i in visible.indices.reversed()) {
                val marker = visible[i]
                painter.draw(this, marker, marker.id == selected)
            }
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val id = pickFacility(visible, Offset(e.x / density, e.y / density), selected)
        visible.firstOrNull { it.id == id }?.let { onAnchor(it.center * density) }
        state.selectedId = id
        return true
    }
}
