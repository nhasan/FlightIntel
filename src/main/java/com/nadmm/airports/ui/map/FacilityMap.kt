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

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.navigation.LocalDrawerOpen
import kotlin.math.roundToInt
import org.osmdroid.util.GeoPoint

internal data class MapOrigin(val latitude: Double, val longitude: Double, val radiusNm: Int)
internal data class MapCamera(val center: GeoPoint, val zoom: Double)

internal class FacilityMapState {
    var camera: MapCamera? = null
    var selectedId by mutableStateOf<String?>(null)
    var fitRequest by mutableIntStateOf(0)
        private set

    fun recenter() {
        selectedId = null
        camera = null
        fitRequest++
    }
}

private val ActionSize = 48.dp
private val ActionMargin = 12.dp
private val ScaleClearance = 38.dp

/** Shared by the buttons, marker labels and popups, in dp inside the safe map area. */
internal fun mapActionBounds(viewport: Rect): Rect {
    val horizontal = viewport.height < (ScaleClearance + ActionSize * 2).value
    val width = if (horizontal) 2 * ActionSize.value else ActionSize.value
    val height = if (horizontal) ActionSize.value else 2 * ActionSize.value
    val right = viewport.right - ActionMargin.value
    val top = maxOf(viewport.top, viewport.bottom - ScaleClearance.value - height)
    return Rect(right - width, top, right, top + height)
}

@Composable
internal fun MapActionSurface(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier,
        shape = CircleShape, shadowElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        content = content,
    )
}

@Composable
private fun FacilityMapActions(
    recenter: () -> Unit, label: String, bounds: Rect, modifier: Modifier,
    legendLabel: String, showLegend: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var legend by rememberSaveable { mutableStateOf(false) }
    MapActionSurface(modifier.absolutePadding(right = ActionMargin, top = bounds.top.dp)) {
        @Composable
        fun Buttons() {
            IconButton(onClick = { legend = true }, modifier = Modifier.size(ActionSize)) {
                Icon(painterResource(R.drawable.ic_outline_info_24), legendLabel)
            }
            IconButton(onClick = recenter, modifier = Modifier.size(ActionSize)) {
                Icon(painterResource(R.drawable.ic_outline_my_location_24), label)
            }
        }
        if (bounds.width > bounds.height) Row { Buttons() } else Column { Buttons() }
    }
    if (legend) showLegend { legend = false }
}

/** Keep map controls and any floating card inside the usable area, above attribution and scale. */
@Composable
internal fun MapControls(
    recenter: () -> Unit,
    offlineHeight: Int,
    recenterLabel: String,
    legendLabel: String,
    legend: @Composable (dismiss: () -> Unit) -> Unit,
    content: @Composable BoxScope.(Rect) -> Unit = {},
) {
    BoxWithConstraints(
        Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)
            .padding(top = with(LocalDensity.current) { offlineHeight.toDp() }),
    ) {
        val buttons = mapActionBounds(Rect(0f, 0f, maxWidth.value, maxHeight.value))
        FacilityMapActions(recenter, recenterLabel, buttons, Modifier.align(AbsoluteAlignment.TopRight), legendLabel, legend)
        content(buttons)
    }
}

@Composable
internal fun <M : FacilityMarker> FacilityMap(
    state: FacilityMapState,
    origin: MapOrigin?,
    originId: String?,
    markers: List<MappedFacility<M>>,
    active: Boolean,
    painter: (Context) -> FacilityPainter<M>,
    fitFavorites: String,
    legendLabel: String,
    legend: @Composable (dismiss: () -> Unit) -> Unit,
    refreshing: Boolean = false,
    popup: @Composable (M) -> Unit,
) {
    val selected = markers.firstOrNull { it.marker.id == state.selectedId }?.marker
    var anchor by remember { mutableStateOf(Offset.Unspecified) }
    var cardBounds by remember(selected?.id) { mutableStateOf<Rect?>(null) }
    var offlineHeight by remember { mutableIntStateOf(0) }
    BackHandler(enabled = active && selected != null && !LocalDrawerOpen.current) { state.selectedId = null }
    Box(Modifier.fillMaxSize()) {
        FacilityMapTiles(
            state, markers, origin, selected?.id, cardBounds, painter, { anchor = it }, { offlineHeight = it },
        )
        if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
        val label = when {
            origin == null -> fitFavorites
            originId != null -> "Recenter on $originId"
            else -> "Recenter on my location"
        }
        MapControls(state::recenter, offlineHeight, label, legendLabel, legend) { buttons ->
            if (selected != null && anchor != Offset.Unspecified) key(selected.id) {
                Box(Modifier.clearOfMarker(anchor, buttons) { cardBounds = it }.verticalScroll(rememberScrollState())) {
                    popup(selected)
                }
            }
        }
    }
}

/** Let a long card scroll on the side with the most room. Never pan the map to accommodate it. */
private fun Modifier.clearOfMarker(
    anchor: Offset, buttons: Rect, onBounds: (Rect) -> Unit,
) = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val wide = width > height && width >= 500.dp.roundToPx()
    val gap = 10.dp.roundToPx()
    val clearance = 24.dp.roundToPx()
    val right = wide && anchor.x < width / 2
    val actions = width - buttons.left.dp.roundToPx()
    val rightInset = if (right) actions else 0
    val panelWidth = minOf(
        460.dp.roundToPx(), if (wide) width / 2 - 3 * gap else width - 2 * gap,
        if (right) width - rightInset - gap - anchor.x.roundToInt() - clearance else width,
    )
    // In portrait, leave room below the card unless the buttons fit beside it.
    val stacked = !wide && (width - panelWidth) / 2 < actions + gap
    val bottom = when {
        stacked -> buttons.top.dp.roundToPx() - gap
        wide -> height - clearance
        else -> height - ScaleClearance.roundToPx()
    }
    val above = minOf(bottom, anchor.y.roundToInt() - clearance) - gap
    val below = bottom - anchor.y.roundToInt() - clearance
    val panel = measurable.measure(constraints.copy(
        minWidth = 0, minHeight = 0,
        maxWidth = panelWidth.coerceAtLeast(0),
        maxHeight = (if (wide) bottom - gap else maxOf(above, below)).coerceAtLeast(0),
    ))
    layout(width, height) {
        val x = when {
            !wide -> (width - panel.width) / 2
            right -> width - gap - rightInset - panel.width
            else -> gap
        }
        val y = if (wide || below >= panel.height) bottom - panel.height else gap
        // Report the visible part of a scrollable card, relative to the safe area in dp.
        onBounds(Rect(x / density, y / density, (x + panel.width) / density, (y + panel.height) / density))
        panel.place(x, y)
    }
}
