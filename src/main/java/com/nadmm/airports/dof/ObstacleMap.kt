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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.core.view.isInvisible
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.nadmm.airports.R
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.utils.OsmMaps
import kotlinx.coroutines.delay
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.hypot
import kotlin.time.Duration.Companion.seconds

/** Retain the view and selection across rotation without retaining an Android View. */
internal class ObstacleMapState {
    var center: GeoPoint? = null
    var zoom = 0.0
    var following = true
    var selected by mutableStateOf<ObstacleRow?>(null)
    var hintDismissed by mutableStateOf(false)
    var recenterRequest by mutableIntStateOf(0)
        private set

    fun select(row: ObstacleRow?) {
        if (row != null) hintDismissed = true
        selected = row
    }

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
    position: Location?,
    placeName: String?,
    state: ObstacleMapState,
    active: Boolean,
    onViewport: (BoundingBox) -> Unit,
) {
    val owner = rememberLifecycleOwner()
    val selected = state.selected
    var anchor by remember { mutableStateOf(Offset.Zero) }
    var offlineHeight by remember { mutableIntStateOf(0) }
    val hint = !state.hintDismissed && active && status == null
    LaunchedEffect(hint) {
        if (hint) {
            delay(5.seconds)
            state.hintDismissed = true
        }
    }
    BackHandler(enabled = active && selected != null) { state.selected = null }
    val background = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = OsmMaps.POPUP_BACKGROUND_ALPHA)
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                OsmMaps.configure(context)
                ObstacleMapView(context, owner, state, placeName, onViewport,
                    onAnchor = { anchor = it }, onOfflineHeight = { offlineHeight = it })
            },
            update = { it.show(nearby, position, selected, state.recenterRequest) },
        )
        Box(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)
            .padding(top = with(LocalDensity.current) { offlineHeight.toDp() })) {
            when {
                status != null -> Surface(
                    modifier = Modifier.align(if (nearby == null) Alignment.Center else Alignment.TopCenter)
                        .padding(12.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Text(status, Modifier.padding(16.dp))
                }
                selected != null && nearby != null -> {
                    val details = remember(nearby, selected) { nearby.describe(selected) }
                    Surface(
                        modifier = Modifier.clearOfSymbol(anchor).widthIn(max = 480.dp).fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = background,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        BoxWithConstraints {
                            val compact = maxHeight < 170.dp
                            Box(Modifier.verticalScroll(rememberScrollState())) {
                                ObstacleDetails(details, selected in nearby.highlights.near, compact = compact) {
                                    state.selected = null
                                }
                            }
                        }
                    }
                }
                hint -> Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = background,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(stringResource(R.string.dof_map_hint), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Prefer the bottom above the scale. On a short map use the opposite side of the symbol. */
private fun Modifier.clearOfSymbol(anchor: Offset) = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val wide = width > height && width >= 580.dp.roundToPx()
    val gap = (if (wide) 8.dp else 12.dp).roundToPx()
    val bottom = height - (if (wide) 24.dp else 40.dp).roundToPx()
    // Leave room for the selected symbol even if it is centered.
    val availableWidth = if (wide) width / 2 - 16.dp.roundToPx() else width
    val panel = measurable.measure(constraints.copy(
        minHeight = 0, minWidth = 0,
        maxWidth = (availableWidth - 2 * gap).coerceAtLeast(0),
        maxHeight = (bottom - gap).coerceAtLeast(0),
    ))
    layout(width, height) {
        val y = bottom - panel.height
        if (wide) {
            panel.place(if (anchor.x < width / 2) width - gap - panel.width else gap, y)
        } else {
            val cover = anchor.y + 40.dp.toPx() >= y
            panel.place((width - panel.width) / 2, if (cover) gap else y)
        }
    }
}

private class ObstacleMapView(
    context: Context,
    owner: LifecycleOwner,
    private val state: ObstacleMapState,
    placeName: String?,
    private val onViewport: (BoundingBox) -> Unit,
    private val onAnchor: (Offset) -> Unit,
    onOfflineHeight: (Int) -> Unit,
) : FrameLayout(context) {
    private val map = MapView(context)
    private val overlay = ObstacleOverlay(context, state::select)
    private var positioned = false
    private var request = state.recenterRequest
    private var lastPosition: Location? = null
    private val padding = (16 * resources.displayMetrics.density).toInt()
    private val settled = Runnable {
        if (positioned && map.width > 0 && map.height > 0) {
            state.center = GeoPoint(map.mapCenter)
            state.zoom = map.zoomLevelDouble
            updateAnchor()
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

    private fun updateAnchor() {
        val row = state.selected ?: return
        if (map.width > 0 && map.height > 0) {
            val point = map.projection.toPixels(GeoPoint(row.latitude, row.longitude), null)
            onAnchor(Offset((point.x - paddingLeft).toFloat(), point.y.toFloat()))
        }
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
        updateAnchor()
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
