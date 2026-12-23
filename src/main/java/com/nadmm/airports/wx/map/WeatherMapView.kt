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
import com.nadmm.airports.wx.WeatherOrigin
import com.nadmm.airports.wx.WeatherRow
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
import kotlin.math.log2

internal class MappedStation(val point: GeoPoint, val marker: PlotMarker)

internal fun stationPlots(rows: List<WeatherRow>, now: Long) = rows.mapNotNull { row ->
    val latitude = row.station.latitude?.takeIf { it in -85.0511..85.0511 } ?: return@mapNotNull null
    val longitude = row.station.longitude?.takeIf { it in -180.0..180.0 } ?: return@mapNotNull null
    MappedStation(GeoPoint(latitude, longitude), PlotMarker(StationPlot(row, now)))
}.sortedWith(
    compareByDescending<MappedStation> { it.marker.plot.row.station.isSearchOrigin }
        .thenBy { it.marker.plot.row.category }.thenBy { it.marker.plot.id }
)

@Composable
internal fun WeatherMapTiles(
    state: WeatherMapState, stations: List<MappedStation>, origin: WeatherOrigin?, selected: String?,
    onAnchor: (Offset) -> Unit, onOfflineHeight: (Int) -> Unit,
) {
    val owner = rememberLifecycleOwner()
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            OsmMaps.configure(context)
            WeatherMapView(context, owner, state, onAnchor, onOfflineHeight)
        },
        update = { it.show(stations, origin, selected, state.fitRequest) },
    )
}

/** The view owns its tiles and drawables. Each source retains only its camera and station ID. */
@SuppressLint("ViewConstructor") // Created exclusively by AndroidView with the page's lifecycle and camera.
private class WeatherMapView(
    context: Context, owner: LifecycleOwner, private val state: WeatherMapState,
    onAnchor: (Offset) -> Unit, onOfflineHeight: (Int) -> Unit,
) : FrameLayout(context), MapListener {
    private val density = resources.displayMetrics.density
    private val map = MapView(context)
    private val overlay = StationOverlay(map, state) { onAnchor(it.copy(x = it.x - paddingLeft)) }
    private val ring = Polyline(map).apply {
        outlinePaint.color = ContextCompat.getColor(context, R.color.dashed_line)
        outlinePaint.strokeWidth = 2 * density
        outlinePaint.pathEffect = DashPathEffect(floatArrayOf(7 * density, 5 * density), 0f)
        infoWindow = null
    }
    private var radiusPoints = emptyList<GeoPoint>()
    private var origin: WeatherOrigin? = null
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
                map.removeMapListener(this@WeatherMapView)
                map.onDetach()
            }
        })
    }

    fun show(stations: List<MappedStation>, area: WeatherOrigin?, selected: String?, fitRequest: Int) {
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
            // Keep the temporary zoom buttons out from under a translucent station card.
            val visibility = if (selected == null) {
                CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT
            } else CustomZoomButtonsController.Visibility.NEVER
            map.zoomController.setVisibility(visibility)
        }
        overlay.stations = stations
        overlay.selected = selected
        if (request != fitRequest || (changed && state.camera == null)) {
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
                val points = radiusPoints.ifEmpty { overlay.stations.map { it.point } }
                val [west, east] = longitudeBounds(points.map { it.longitude })
                val box = BoundingBox(points.maxOf { it.latitude }, east, points.minOf { it.latitude }, west)
                val margin = minOf((32 * density).toInt(), minOf(map.width, map.height) / 4)
                map.zoomToBoundingBox(box, false, margin, 11.0, null)
            } else {
                map.controller.setZoom(camera.zoom)
                map.controller.setCenter(camera.center)
            }
            // Rotation can leave a selected plot off the short side of the map.
            val point = overlay.stations.firstOrNull { it.marker.plot.id == overlay.selected }?.point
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
            state.camera = WeatherCamera(GeoPoint(map.mapCenter), map.zoomLevelDouble)
        }
        return false
    }
}

private class StationOverlay(
    private val map: MapView, private val state: WeatherMapState, private val onAnchor: (Offset) -> Unit,
) : Overlay() {
    var origin: GeoPoint? = null
    var stations = emptyList<MappedStation>()
    var selected: String? = null
    private val density = map.resources.displayMetrics.density
    private val painter = StationPlotPainter(map.context)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val visible = mutableListOf<PlotMarker>()
    private val pixel = Point()

    override fun draw(canvas: Canvas, projection: Projection) {
        val safe = OsmMaps.safeArea(map)
        val viewport = Rect(safe.left / density, 0f, safe.right / density, safe.bottom / density)
        visible.clear()
        for (station in stations) {
            projection.toPixels(station.point, pixel)
            val marker = station.marker
            marker.center = Offset(pixel.x / density, pixel.y / density)
            if (pixel.x !in 0 until map.width || pixel.y !in 0 until map.height) continue
            if (marker.plot.id == selected) {
                visible.add(0, marker)
                onAnchor(Offset(pixel.x.toFloat(), pixel.y.toFloat()))
            } else visible.add(marker)
        }
        layoutPlots(visible, viewport, projection.zoomLevel)
        canvas.withScale(density, density) {
            origin?.let {
                projection.toPixels(it, pixel)
                val x = pixel.x / this@StationOverlay.density
                val y = pixel.y / this@StationOverlay.density
                dot.color = Color.WHITE
                drawCircle(x, y, 7f, dot)
                dot.color = 0xff2c4054.toInt()
                drawCircle(x, y, 5f, dot)
            }
            for (i in visible.indices.reversed()) {
                val marker = visible[i]
                painter.draw(this, marker, marker.plot.id == selected)
            }
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val id = pickStation(visible, Offset(e.x / density, e.y / density), selected)
        visible.firstOrNull { it.plot.id == id }?.let { onAnchor(it.center * density) }
        state.selectedId = id
        return true
    }
}
