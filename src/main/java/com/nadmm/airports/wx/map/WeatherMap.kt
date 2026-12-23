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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.wx.WeatherOrigin
import com.nadmm.airports.wx.WeatherRow
import org.osmdroid.util.GeoPoint
import kotlin.math.roundToInt

internal data class WeatherCamera(val center: GeoPoint, val zoom: Double)

internal class WeatherMapState {
    var camera: WeatherCamera? = null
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

/** Shared by the buttons, station labels and popups, in dp inside the safe map area. */
internal fun mapActionBounds(viewport: Rect): Rect {
    val horizontal = viewport.height < (ScaleClearance + ActionSize * 2).value
    val width = if (horizontal) 2 * ActionSize.value else ActionSize.value
    val height = if (horizontal) ActionSize.value else 2 * ActionSize.value
    val right = viewport.right - ActionMargin.value
    val top = maxOf(viewport.top, viewport.bottom - ScaleClearance.value - height)
    return Rect(right - width, top, right, top + height)
}

@Composable
private fun WeatherMapActions(state: WeatherMapState, label: String, bounds: Rect, modifier: Modifier) {
    var legend by rememberSaveable { mutableStateOf(false) }
    Surface(
        modifier.absolutePadding(right = ActionMargin, top = bounds.top.dp),
        shape = CircleShape, shadowElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        @Composable
        fun Buttons() {
            IconButton(onClick = { legend = true }, modifier = Modifier.size(ActionSize)) {
                Icon(painterResource(R.drawable.ic_outline_info_24), "Station plot legend")
            }
            IconButton(onClick = state::recenter, modifier = Modifier.size(ActionSize)) {
                Icon(painterResource(R.drawable.ic_outline_my_location_24), label)
            }
        }
        if (bounds.width > bounds.height) Row { Buttons() } else Column { Buttons() }
    }
    if (legend) StationPlotLegend { legend = false }
}

@Composable
internal fun WeatherMap(
    state: WeatherMapState, origin: WeatherOrigin?, airportCode: String?, rows: List<WeatherRow>, now: Long,
    refreshing: Boolean, active: Boolean, popup: @Composable (WeatherRow) -> Unit,
) {
    val stations = remember(rows, now) { stationPlots(rows, now) }
    if (stations.isEmpty()) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets), contentAlignment = Alignment.Center) {
            Text("No station coordinates available.")
        }
        return
    }
    val selectedId = state.selectedId
    val selected = stations.firstOrNull { it.marker.plot.id == selectedId }?.marker?.plot
    var anchor by remember { mutableStateOf(Offset.Unspecified) }
    var offlineHeight by remember { mutableIntStateOf(0) }
    BackHandler(enabled = active && selected != null) { state.selectedId = null }
    Box(Modifier.fillMaxSize()) {
        WeatherMapTiles(state, stations, origin, selected?.id, { anchor = it }, { offlineHeight = it })
        if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)
            .padding(top = with(LocalDensity.current) { offlineHeight.toDp() })) {
            val buttons = mapActionBounds(Rect(0f, 0f, maxWidth.value, maxHeight.value))
            val label = when {
                origin == null -> "Fit all favorite stations"
                airportCode != null -> "Recenter on $airportCode"
                else -> "Recenter on my location"
            }
            WeatherMapActions(state, label, buttons, Modifier.align(AbsoluteAlignment.TopRight))
            if (selected != null && anchor != Offset.Unspecified) key(selected.id) {
                Box(Modifier.clearOfStation(anchor, buttons).verticalScroll(rememberScrollState())) {
                    popup(selected.row)
                }
            }
        }
    }
}

/** Let a long card scroll on the side with the most room. Never pan the map to accommodate it. */
private fun Modifier.clearOfStation(anchor: Offset, buttons: Rect) = layout { measurable, constraints ->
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
        panel.place(x, y)
    }
}
