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

package com.nadmm.airports.dof

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.core.view.doOnLayout
import androidx.core.view.isInvisible
import androidx.lifecycle.LifecycleOwner
import com.nadmm.airports.ui.map.MapContainer
import com.nadmm.airports.ui.map.MapControls
import com.nadmm.airports.ui.map.MapViewport
import com.nadmm.airports.ui.map.mapBounds
import com.nadmm.airports.utils.GeoUtils
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon

private fun startBox(position: GeoPoint): BoundingBox {
    val meters = 5 * GeoUtils.METERS_PER_NAUTICAL_MILE.toDouble()
    return checkNotNull(mapBounds(Polygon.pointsAsCircle(position, meters)))
}

@Composable
internal fun ObstacleMap(
    nearby: NearbyObstacles?,
    status: String?,
    clearFilters: (() -> Unit)?,
    position: Location?,
    airport: ObstacleSource.Airport?,
    state: ObstacleMapState,
    refreshing: Boolean,
    sheetHeight: Int,
    onViewport: (BoundingBox) -> Unit,
) {
    val reference = airport?.code ?: "my location"
    val density = LocalDensity.current
    val graphics = LocalGraphicsContext.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val symbols = remember(density.density, graphics) { ObstacleSymbolRenderer(density.density, graphics) }
    val labels = remember(measurer, graphics, density, airport?.label) {
        ObstacleLabelRenderer(measurer, graphics, density.density, airport?.label)
    }
    MapControls(
        recenter = state::recenter,
        recenterLabel = "Recenter on $reference",
        useLocation = airport == null,
        legendLabel = "Obstacle map legend",
        legend = { ObstacleLegend(reference, symbols, it) },
        showControls = position != null,
        refreshing = refreshing && nearby != null,
        mapKey = labels,
        factory = { context, viewport -> ObstacleMapView(context, viewport, state, symbols, labels, onViewport) },
        update = { it.show(nearby, position, state.selected, state.recenterRequest, sheetHeight) },
    ) { viewport ->
        if (status != null) {
            if (position == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ObstacleStatus(status, null) }
            } else {
                val buttons = viewport.controls.bounds
                val right = if (buttons.top < 96f) (buttons.width + 24).dp else 12.dp
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter)
                        .absolutePadding(left = 12.dp, right = right, top = 8.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    ObstacleStatus(status, clearFilters, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
            }
        }
    }
}

/** Shift only the projection while the sheet is open, keeping the query and saved camera unchanged. */
internal fun obstacleSheetOffset(position: Int, available: Int, margin: Int): Int {
    if (available < 4 * margin) return 0
    return position.coerceIn(3 * margin, available - margin) - position
}

/** osmdroid floors projected coordinates. Restoring a pixel's edge can drift one pixel per visit. */
internal fun TileSystem.obstacleCameraCenter(x: Long, y: Long, world: Double) = GeoPoint(
    getLatitudeFromY01((y + 0.5) / world, true),
    getLongitudeFromX01((x + 0.5) / world, true),
)

private fun Projection.cameraCenter(): GeoPoint {
    val pixel = toMercatorPixels(screenCenterX, screenCenterY, null)
    return MapView.getTileSystem().obstacleCameraCenter(pixel.x, pixel.y, worldMapSize)
}

@SuppressLint("ViewConstructor")
private class ObstacleMapView(
    context: Context, initialViewport: MapViewport, private val state: ObstacleMapState,
    symbols: ObstacleSymbolRenderer, labels: ObstacleLabelRenderer,
    private val onViewport: (BoundingBox) -> Unit,
) : MapContainer(context, initialViewport) {
    private val overlay = ObstacleOverlay(this, symbols, labels) { state.selected = it }
    private var positioned = false
    private var request = state.recenterRequest
    private var lastPosition: Location? = null
    private var selection: ObstacleRow? = null
    private var sheet = 0
    private val padding = (16 * viewport.pixelsPerDp).toInt()
    private val settled = Runnable {
        if (positioned && width > 0 && height > 0) {
            saveCamera()
            onViewport(unshiftedProjection().boundingBox.clone())
            positionSelection()
        }
    }

    private fun saveCamera() {
        if (!positioned || !isLaidOut) return
        state.center = projection.cameraCenter()
        state.zoom = zoomLevelDouble
    }

    private fun unshiftedProjection() = projection.let {
        if (mapCenterOffsetX == 0 && mapCenterOffsetY == 0) it
        else Projection(
            it.zoomLevel, it.width, it.height, it.cameraCenter(), mapOrientation,
            isHorizontalMapRepetitionEnabled, isVerticalMapRepetitionEnabled, 0, 0,
        )
    }

    private fun positionSelection() {
        val item = selection
        var dx = 0
        var dy = 0
        if (item != null && sheet > 0 && isLaidOut) {
            val pixel = unshiftedProjection().toPixels(GeoPoint(item.latitude, item.longitude), null)
            dx = obstacleSheetOffset(pixel.x, width, padding)
            dy = obstacleSheetOffset(pixel.y, height - sheet, padding)
        }
        if (mapCenterOffsetX != dx || mapCenterOffsetY != dy) {
            setMapCenterOffset(dx, dy)
            invalidate()
        }
    }

    init {
        minZoomLevel = 9.0
        overlays.add(overlay)
        overlays.add(DragWatcher(state))
        addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?) = changed()
            override fun onZoom(event: ZoomEvent?): Boolean {
                // Switch airport can open before the debounced viewport update.
                if (positioned && isLaidOut) state.zoom = zoomLevelDouble
                return changed()
            }
        })
        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> changed() }
    }

    override val zoomCenter get() = overlay.origin?.takeIf { state.following } ?: super.zoomCenter

    override fun onPause(owner: LifecycleOwner) {
        saveCamera()
        super.onPause(owner)
    }

    override fun release() {
        positioned = false
        removeCallbacks(settled)
        super.release()
        overlay.release()
    }

    private fun changed(): Boolean {
        if (positioned) {
            removeCallbacks(settled)
            postDelayed(settled, 300)
        }
        return true
    }

    fun show(nearby: NearbyObstacles?, position: Location?, selected: ObstacleRow?, recenter: Int, sheetHeight: Int) {
        isInvisible = position == null
        // Measure the real map before the first lookup, including when List is the restored tab.
        if (position == null) return
        val point = GeoPoint(position.latitude, position.longitude)
        overlay.origin = point
        if (nearby != null) overlay.setObstacles(nearby.obstacles, nearby.highlights, selected)
        else overlay.setObstacles(emptyList(), ObstacleHighlights(), null)
        when {
            !positioned -> {
                positioned = true
                val center = state.center
                doOnLayout {
                    if (state.zoom in minZoomLevel..maxZoomLevel) {
                        controller.setZoom(state.zoom)
                        controller.setCenter(center ?: point)
                    } else {
                        zoomToBoundingBox(startBox(point), false, padding)
                    }
                    changed()
                }
            }
            request != recenter -> {
                request = recenter
                zoomToBoundingBox(startBox(point), true, padding)
            }
            state.following &&
                (position.latitude != lastPosition?.latitude || position.longitude != lastPosition?.longitude) ->
                controller.animateTo(point)
        }
        selection = selected
        sheet = sheetHeight
        positionSelection()
        lastPosition = position
        invalidate()
    }
}

/** Android can take over an edge swipe for Back after the map has already scrolled. */
private class DragWatcher(private val state: ObstacleMapState) : Overlay() {
    private var singleFinger = false
    private var start: GeoPoint? = null
    private var wasFollowing = false

    override fun onTouchEvent(event: MotionEvent, mapView: MapView): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> singleFinger = true
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.actionMasked == MotionEvent.ACTION_CANCEL) start?.let {
                    state.following = wasFollowing
                    mapView.controller.setCenter(it)
                }
                singleFinger = false
                start = null
            }
        }
        return false
    }

    // osmdroid calls this before applying the drag, after its own touch threshold.
    override fun onScroll(
        first: MotionEvent?, current: MotionEvent, dx: Float, dy: Float, mapView: MapView,
    ): Boolean {
        if (singleFinger && start == null) {
            start = mapView.projection.cameraCenter()
            wasFollowing = state.following
            state.following = false
        }
        return false
    }
}
