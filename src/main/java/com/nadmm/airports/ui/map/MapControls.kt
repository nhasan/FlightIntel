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
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nadmm.airports.R
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.utils.OsmMaps

/** The tiles run behind system bars. Controls and popup cards share the inset viewport. */
@Composable
internal fun <T : MapContainer> MapControls(
    recenter: () -> Unit, recenterLabel: String, legendLabel: String,
    legend: @Composable (dismiss: () -> Unit) -> Unit,
    factory: (Context, MapViewport) -> T, update: (T) -> Unit,
    useLocation: Boolean = false, popup: Boolean = false, showControls: Boolean = true,
    refreshing: Boolean = false, mapKey: Any? = null,
    content: @Composable BoxScope.(MapViewport) -> Unit = {},
) {
    val owner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val offline = mapOffline()
    var showLegend by rememberSaveable { mutableStateOf(false) }
    var view by remember(mapKey, density) { mutableStateOf<MapContainer?>(null) }
    var consumed by remember { mutableStateOf(WindowInsets(0, 0, 0, 0)) }
    Column(Modifier.fillMaxSize()) {
        if (offline) MapOfflineBanner()
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).onConsumedWindowInsetsChanged { consumed = it }) {
            // Match the padding Compose applies to the controls without shrinking the tile surface.
            val insets = screenInsets
            val size = IntSize(constraints.maxWidth, constraints.maxHeight)
            val viewport = insets.exclude(consumed).mapViewport(size, density, LocalLayoutDirection.current, popup)
            // Overlays cache measured text and hit targets at construction. Resizing only updates the viewport.
            key(mapKey, density) {
                val scale = rememberMapScaleRenderer(density)
                AndroidView(
                    // Keep osmdroid tiles clear of adjacent pages while the obstacle map tracks the device.
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                    factory = { context ->
                        OsmMaps.configure(context)
                        factory(context, viewport).also {
                            it.attach(owner)
                            view = it
                        }
                    },
                    update = {
                        it.updateMap(offline, scale, viewport)
                        update(it)
                    },
                    onRelease = { it.release() },
                )
            }
            if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.fillMaxSize().windowInsetsPadding(insets)) {
                val layout = viewport.controls
                content(viewport)
                if (showControls) {
                    val map = view ?: return@Box
                    MapButtons(
                        layout, map, useLocation, recenterLabel, legendLabel, recenter, { showLegend = true },
                        Modifier.align(AbsoluteAlignment.TopLeft)
                            .absoluteOffset(layout.bounds.left.dp, layout.bounds.top.dp),
                    )
                }
            }
        }
    }
    if (showLegend) legend { showLegend = false }
}

@Composable
private fun MapButtons(
    layout: MapControlLayout, map: MapContainer, useLocation: Boolean, recenterLabel: String,
    legendLabel: String, recenter: () -> Unit, openLegend: () -> Unit, modifier: Modifier,
) {
    @Composable
    fun Groups() {
        if (layout.showZoom) ButtonGroup(layout.horizontal) {
            ZoomButton(map, inward = !layout.horizontal)
            ZoomButton(map, inward = layout.horizontal)
        }
        ButtonGroup(layout.horizontal) {
            MapButton(R.drawable.ic_outline_info_24, legendLabel, onClick = openLegend)
            val icon = if (useLocation) R.drawable.ic_outline_my_location_24 else R.drawable.ic_outline_fit_screen_24
            MapButton(icon, recenterLabel) {
                map.stopAnimation()
                recenter()
            }
        }
    }
    val spacing = Arrangement.spacedBy(MAP_GROUP_GAP.dp)
    if (layout.bounds.width > layout.bounds.height) Row(modifier, horizontalArrangement = spacing) { Groups() }
    else Column(modifier, verticalArrangement = spacing) { Groups() }
}

@Composable
private fun ZoomButton(map: MapContainer, inward: Boolean) {
    if (inward) {
        MapButton(R.drawable.ic_outline_add_24, "Zoom in", map.zoomInEnabled) { map.zoom(true) }
    } else {
        MapButton(R.drawable.ic_outline_remove_24, "Zoom out", map.zoomOutEnabled) { map.zoom(false) }
    }
}

@Composable
private fun ButtonGroup(horizontal: Boolean, buttons: @Composable () -> Unit) {
    MapActionSurface(Modifier) {
        if (horizontal) Row { buttons() } else Column { buttons() }
    }
}

@Composable
internal fun MapActionSurface(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier, shape = CircleShape, shadowElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
        contentColor = MaterialTheme.colorScheme.onSurface, content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapButton(@DrawableRes icon: Int, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick, Modifier.size(MAP_ACTION_SIZE.dp), enabled = enabled) {
            Icon(painterResource(icon), label, Modifier.size(24.dp))
        }
    }
}
