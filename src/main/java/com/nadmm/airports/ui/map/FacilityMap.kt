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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.navigation.LocalDrawerOpen
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import org.osmdroid.util.GeoPoint

@Serializable
internal data class MapOrigin(val latitude: Double, val longitude: Double, val radiusNm: Int)
internal data class MapCamera(val center: GeoPoint, val zoom: Double)

internal class FacilityMapState {
    var camera: MapCamera? = null
    private var selection by mutableStateOf<String?>(null)
    private var dismissedId: String? = null
    var selectedId: String?
        get() = selection
        set(value) {
            selection = value
            dismissedId = null
        }
    var fitRequest by mutableIntStateOf(0)
        private set

    // The modal consumes the next tap. Continue through coincident markers after it closes.
    fun dismissSheet(id: String) {
        if (selectedId != id) return
        selectedId = null
        dismissedId = id
    }

    fun pick(markers: List<FacilityMarker>, point: Offset): String? {
        selectedId = pickFacility(markers, point, selectedId ?: dismissedId)
        return selectedId
    }

    fun recenter() {
        selectedId = null
        camera = null
        fitRequest++
    }
}

/** An untouched map fits the current window. Retain an open marker even without a manual camera. */
internal val facilityMapSaver = mapSaver(
    save = { state: FacilityMapState ->
        buildMap {
            state.camera?.let { put("camera", doubleArrayOf(it.center.latitude, it.center.longitude, it.zoom)) }
            state.selectedId?.let { put("selected", it) }
        }
    },
    restore = { values ->
        FacilityMapState().apply {
            (values["camera"] as? DoubleArray)?.let { camera = MapCamera(GeoPoint(it[0], it[1]), it[2]) }
            selectedId = values["selected"] as? String
        }
    },
)

@Composable
internal fun rememberDetailMapState() = rememberSaveable(saver = facilityMapSaver) { FacilityMapState() }

@Composable
internal fun <M : FacilityMarker> FacilityMap(
    state: FacilityMapState,
    origin: MapOrigin?,
    originId: String?,
    markers: List<MappedFacility<M>>,
    painter: FacilityPainter<M>,
    fitFavorites: String,
    legendLabel: String,
    legendTitle: String = legendLabel,
    legend: @Composable ColumnScope.() -> Unit,
    refreshing: Boolean = false,
    sheetSize: IntSize = IntSize.Zero,
    active: Boolean = true,
    popup: (@Composable (M) -> Unit)? = null,
) {
    val selected = state.selectedId?.let { id -> markers.firstOrNull { it.marker.id == id }?.marker }
    val showPopup = popup != null && selected != null
    val radius = remember { SearchRadiusRenderer(unitsPerDp = 1f) }
    var anchor by remember { mutableStateOf(Offset.Unspecified) }
    var cardBounds by remember(selected?.id) { mutableStateOf<Rect?>(null) }
    BackHandler(enabled = active && showPopup && !LocalDrawerOpen.current) { state.selectedId = null }
    val label = when {
        origin == null -> fitFavorites
        originId != null -> "Fit area around $originId"
        else -> "Recenter on my location"
    }
    MapControls(
        recenter = state::recenter, recenterLabel = label, legendLabel = legendLabel,
        legend = { dismiss ->
            MapLegend(legendTitle, dismiss, spacing = 8.dp) {
                origin.searchRadiusLabel(originId)?.let { SearchRadiusLegend(it, radius) }
                legend()
            }
        },
        useLocation = origin != null && originId == null, popup = selected != null, refreshing = refreshing,
        mapKey = painter,
        factory = { context, viewport ->
            FacilityMapView(context, viewport, state, painter, radius) { if (popup != null) anchor = it }
        },
        update = { it.show(markers, origin, selected?.id, cardBounds, sheetSize) },
    ) { viewport ->
        if (showPopup && anchor != Offset.Unspecified) key(selected.id) {
            val position = Modifier.clearOfMarker(viewport, anchor) { cardBounds = it }
            Box(position.verticalScroll(rememberScrollState())) {
                popup(selected)
            }
        }
    }
}

/** Let a long card scroll on the side with the most room. Never pan the map to accommodate it. */
private fun Modifier.clearOfMarker(
    viewport: MapViewport, anchor: Offset, onBounds: (Rect) -> Unit,
) = layout { measurable, constraints ->
    val space = FacilityPopup(viewport, anchor)
    val panel = measurable.measure(constraints.copy(
        minWidth = 0, minHeight = 0, maxWidth = space.maxWidth, maxHeight = space.maxHeight,
    ))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val position = space.position(panel.width, panel.height)
        // Only the visible part of a scrollable card obscures the labels behind it.
        val [x, y] = position
        onBounds(Rect(x / density, y / density, (x + panel.width) / density, (y + panel.height) / density))
        panel.place(position)
    }
}

/** Size and place the card inside the inset Compose content, in physical pixels. */
internal class FacilityPopup(viewport: MapViewport, projected: Offset) {
    private val width = viewport.safe.width.toInt()
    private val height = viewport.safe.height.toInt()
    private val density = viewport.pixelsPerDp
    private val anchor = viewport.popupAnchor(projected)
    private val buttons = viewport.controls.bounds
    private val wide = width > height && width >= (500 * density).roundToInt()
    private val gap = (10 * density).roundToInt()
    private val clearance = (24 * density).roundToInt()
    private val right = wide && anchor.x < width / 2
    private val actions = width - (buttons.left * density).roundToInt()
    private val rightInset = if (right) actions else 0
    val maxWidth = minOf(
        (460 * density).roundToInt(), if (wide) width / 2 - 3 * gap else width - 2 * gap,
        if (right) width - rightInset - gap - anchor.x.roundToInt() - clearance else width,
    ).coerceAtLeast(0)
    // In portrait, leave room below the card unless the buttons fit beside it.
    private val stacked = !wide && (width - maxWidth) / 2 < actions + gap
    private val bottom = if (stacked) (buttons.top * density).roundToInt() - gap
        else height - (MAP_SCALE_CLEARANCE * density).roundToInt()
    private val above = minOf(bottom, anchor.y.roundToInt() - clearance) - gap
    private val below = bottom - anchor.y.roundToInt() - clearance
    val maxHeight = (if (wide) bottom - gap else maxOf(above, below)).coerceAtLeast(0)

    fun position(panelWidth: Int, panelHeight: Int): IntOffset {
        val x = when {
            !wide -> (width - panelWidth) / 2
            right -> width - gap - rightInset - panelWidth
            else -> gap
        }
        val y = if (wide || below >= panelHeight) bottom - panelHeight else gap
        return IntOffset(x, y)
    }
}
