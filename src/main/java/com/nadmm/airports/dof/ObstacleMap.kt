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

import android.content.Context
import android.location.Location
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.core.view.isInvisible
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.map.MapControls
import com.nadmm.airports.utils.OsmMaps
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.hypot

/** Retain the view and selection across rotation without retaining an Android View. */
internal class ObstacleMapState {
    var center: GeoPoint? = null
    var zoom = 0.0
    var following = true
    var selected by mutableStateOf<ObstacleRow?>(null)
    var recenterRequest by mutableIntStateOf(0)
        private set

    fun recenter() {
        selected = null
        following = true
        recenterRequest++
    }
}

@Composable
internal fun ObstacleMap(
    nearby: NearbyObstacles?,
    status: String?,
    clearFilters: (() -> Unit)?,
    position: Location?,
    placeName: String?,
    state: ObstacleMapState,
    onViewport: (BoundingBox) -> Unit,
) {
    val owner = rememberLifecycleOwner()
    val selected = state.selected
    var offlineHeight by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                OsmMaps.configure(context)
                ObstacleMapView(context, owner, state, placeName, onViewport) { offlineHeight = it }
            },
            update = { it.show(nearby, position, selected, state.recenterRequest) },
        )
        if (nearby != null) {
            val reference = placeName?.substringBefore(" - ") ?: "my location"
            MapControls(
                recenter = state::recenter,
                offlineHeight = offlineHeight,
                recenterLabel = "Recenter on $reference",
                legendLabel = "Obstacle map legend",
                legend = { dismiss -> ObstacleLegend(reference, dismiss) },
            ) { buttons ->
                if (status != null) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopCenter)
                            .padding(horizontal = (buttons.width + 16).dp).padding(top = 8.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        ObstacleStatus(status, clearFilters)
                    }
                }
            }
        } else if (status != null) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets), contentAlignment = Alignment.Center) {
                ObstacleStatus(status, null)
            }
        }
    }
}

private class ObstacleMapView(
    context: Context,
    owner: LifecycleOwner,
    private val state: ObstacleMapState,
    placeName: String?,
    private val onViewport: (BoundingBox) -> Unit,
    onOfflineHeight: (Int) -> Unit,
) : FrameLayout(context) {
    private val map = MapView(context)
    private val overlay = ObstacleOverlay(context) { state.selected = it }
    private var positioned = false
    private var request = state.recenterRequest
    private var lastPosition: Location? = null
    private val padding = (16 * resources.displayMetrics.density).toInt()
    private val settled = Runnable {
        if (positioned && map.width > 0 && map.height > 0) {
            state.center = GeoPoint(map.mapCenter)
            state.zoom = map.zoomLevelDouble
            onViewport(map.boundingBox)
        }
    }

    init {
        addView(map)
        OsmMaps.setUp(map)
        map.minZoomLevel = 9.0
        overlay.centerLabel = placeName
        map.overlays.add(overlay)
        map.overlays.add(DragWatcher(ViewConfiguration.get(context).scaledTouchSlop) { state.following = false })
        OsmMaps.addScaleAndAttribution(map)
        OsmMaps.showWhenOffline(map, owner)
        map.addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?) = changed()
            override fun onZoom(event: ZoomEvent?) = changed()
        })
        map.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ ->
            onOfflineHeight(top)
            changed()
        }
        owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) = map.onResume()
            override fun onPause(owner: LifecycleOwner) = map.onPause()
            override fun onDestroy(owner: LifecycleOwner) {
                positioned = false
                removeCallbacks(settled)
                map.onDetach()
            }
        })
    }

    private fun changed(): Boolean {
        if (positioned) {
            removeCallbacks(settled)
            postDelayed(settled, 300)
        }
        return true
    }

    fun show(nearby: NearbyObstacles?, position: Location?, selected: ObstacleRow?, recenter: Int) {
        map.isInvisible = nearby == null
        if (nearby == null) return
        val here = position ?: nearby.location
        val point = GeoPoint(here.latitude, here.longitude)
        overlay.center = point
        overlay.setObstacles(nearby.obstacles, nearby.highlights, selected)
        when {
            !positioned -> {
                positioned = true
                val center = state.center
                map.doOnLayout {
                    if (center != null) {
                        map.controller.setZoom(state.zoom)
                        map.controller.setCenter(center)
                        // A narrower viewport after rotation can put the selection off screen.
                        state.selected?.let { row ->
                            val target = GeoPoint(row.latitude, row.longitude)
                            if (!map.boundingBox.contains(target)) map.controller.setCenter(target)
                        }
                    } else {
                        map.zoomToBoundingBox(NearbyObstaclesFragment.startBox(here), false, padding)
                    }
                    changed()
                }
            }
            request != recenter -> {
                request = recenter
                map.zoomToBoundingBox(NearbyObstaclesFragment.startBox(here), true, padding)
            }
            state.following && position != null &&
                (position.latitude != lastPosition?.latitude || position.longitude != lastPosition?.longitude) ->
                map.controller.animateTo(point)
        }
        lastPosition = position
        map.invalidate()
    }
}

/** One finger dragging stops following. A tap or a pinch leaves it alone. */
private class DragWatcher(private val slop: Int, private val onDrag: () -> Unit) : Overlay() {
    private var downX = 0f
    private var downY = 0f

    override fun onTouchEvent(event: MotionEvent, mapView: MapView): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_MOVE -> if (event.pointerCount == 1 &&
                hypot(event.x - downX, event.y - downY) > slop) onDrag()
        }
        return false
    }
}
