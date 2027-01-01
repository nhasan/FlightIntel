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

package com.nadmm.airports.wx.chart

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.nadmm.airports.R
import com.nadmm.airports.ui.ChartWindow
import com.nadmm.airports.ui.FlightIntelPullToRefreshBox
import com.nadmm.airports.ui.RefreshGesture
import com.nadmm.airports.ui.RefreshProgressBar
import com.nadmm.airports.ui.ScreenPadding
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.refreshSource
import com.nadmm.airports.ui.rememberInitialLoad
import com.nadmm.airports.ui.screenContentPadding
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.RetryMessage
import com.nadmm.airports.wx.gfa.GfaControls
import com.nadmm.airports.wx.gfa.GfaForecast
import com.nadmm.airports.wx.icing.IcingControls
import com.nadmm.airports.wx.icing.IcingForecast
import com.nadmm.airports.wx.progcharts.ProgChart
import com.nadmm.airports.wx.progcharts.ProgChartControls
import com.nadmm.airports.wx.sigmet.SigmetCategory
import com.nadmm.airports.wx.sigmet.SigmetControls
import com.nadmm.airports.wx.utils.reportTime
import com.nadmm.airports.wx.weatherCardColors
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeatherChartScreen(
    state: ChartState<ImageBitmap>, viewport: MutableState<ChartViewport>, localTime: Boolean, selected: Boolean,
    select: (WeatherChart) -> Unit, refresh: () -> Unit,
) {
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    val preview = rememberSaveableStateHolder()
    val zoom = rememberChartZoom(state, viewport)
    val initial = rememberInitialLoad(state.waitingForImage, state.chart.cacheName)
    val zone = if (localTime) ZoneId.systemDefault() else ZoneId.of("UTC")
    val fetched = state.image?.let { reportTime.format(Instant.ofEpochMilli(state.fetched).atZone(zone)) }
    if (fullScreen) {
        val close = { fullScreen = false }
        BasicAlertDialog(
            onDismissRequest = close, modifier = Modifier.fillMaxSize(),
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            ChartWindow(immersive = false)
            Surface {
                ChartLayout(
                    state, zone, fetched, select, refresh, initial, zoom, toggle = close,
                    modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                )
            }
        }
    } else {
        // Keep the tab's scroll positions without rendering a second chart behind the dialog.
        preview.SaveableStateProvider("inline") {
            ChartLayout(
                state, zone, fetched, select, refresh, initial, zoom = null, toggle = { fullScreen = true },
                modifier = Modifier.fillMaxSize(), selected = selected,
            )
        }
    }
}

@Composable
private fun ChartFrame(
    state: ChartState<ImageBitmap>, selected: Boolean, fullScreen: Boolean, refreshing: Boolean,
    refresh: () -> Unit, modifier: Modifier,
    content: @Composable BoxWithConstraintsScope.(wide: Boolean, controls: Modifier, preview: Modifier) -> Unit,
) {
    val controls = rememberScrollState()
    BoxWithConstraints(modifier) {
        val wide = maxWidth >= 560.dp && maxWidth > maxHeight * 1.2f
        if (fullScreen) {
            content(wide, Modifier.verticalScroll(controls), Modifier)
            if (refreshing) RefreshProgressBar()
        } else {
            val image = rememberScrollState()
            val enabled = selected && !state.loading
            // Replacing a scrollable mid-drag can skip Material's release. Discard the accumulated
            // pull distance with the old layout, keeping both scroll positions above the key.
            key(wide) {
                val gesture = remember(state.chart, enabled) { RefreshGesture() }
                FlightIntelPullToRefreshBox(gesture, refreshing && selected, refresh, enabled = enabled) {
                    this@BoxWithConstraints.content(
                        wide, Modifier.refreshSource(gesture, controls, enabled).verticalScroll(controls),
                        Modifier.refreshSource(gesture, image, enabled).verticalScroll(image),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartLayout(
    state: ChartState<ImageBitmap>, zone: ZoneId, fetched: String?, select: (WeatherChart) -> Unit, refresh: () -> Unit,
    initial: Boolean, zoom: ChartZoom?, toggle: () -> Unit, modifier: Modifier, selected: Boolean = false,
) {
    val close = toggle.takeIf { zoom != null }
    ChartFrame(state, selected, zoom != null, state.loading && !initial, refresh, modifier) { wide, controls, preview ->
        val height = maxHeight
        if (wide) {
            // Beside a landscape chart, the selectors leave its full height available for zooming.
            val em = with(LocalDensity.current) { MaterialTheme.typography.labelLarge.fontSize.toDp() }
            // Use the space beside the fitted chart for the selectors on longer phones.
            val spare = (maxWidth - height * state.chart.product.aspectRatio).coerceAtMost(400.dp)
            // Leave room for four forecast hours and the valid time between both arrows.
            val controlsWidth = if (state.chart is ProgChart) em * 12 + 128.dp else em * 11 + 96.dp
            val panel = minOf(maxWidth * .46f, maxOf(controlsWidth, spare))
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.width(panel).fillMaxHeight().then(controls)
                        .padding(horizontal = ScreenPadding, vertical = 4.dp),
                ) {
                    ChartControls(state.chart, zone, select, close)
                    ChartStatus(state, refresh)
                    if (zoom != null && (fetched != null || state.loading)) {
                        ChartZoomControls(zoom, fetched != null, Modifier.align(Alignment.CenterHorizontally))
                    }
                    if (fetched != null) {
                        ChartInfo(fetched, state.chart.product.source, Modifier.padding(top = 4.dp))
                        if (zoom == null) {
                            TextButton(onClick = toggle) {
                                Icon(painterResource(R.drawable.ic_outline_fullscreen_24), null)
                                Text("Full screen", Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                }
                if (zoom != null) {
                    ChartImage(state, zoom, initial, Modifier.weight(1f).fillMaxHeight())
                } else {
                    // Keep the toolbar scrollable even if the fitted image fills the viewport.
                    Box(Modifier.weight(1f).then(preview)) {
                        WideChartPreview(
                            state, toggle, initial, Modifier.fillMaxWidth().height(height)
                                .padding(end = ScreenPadding, top = 4.dp, bottom = 4.dp),
                        )
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                // Keep the chart reachable with enlarged selectors in a short window.
                Column(
                    Modifier.heightIn(max = height * .5f).then(controls)
                        .padding(horizontal = ScreenPadding, vertical = 4.dp),
                ) {
                    ChartControls(state.chart, zone, select, close)
                    if (zoom != null) ChartStatus(state, refresh)
                }
                if (zoom != null) {
                    ChartImage(state, zoom, initial, Modifier.weight(1f).fillMaxWidth())
                    if (fetched != null || state.loading) {
                        ChartFooter(
                            zoom, fetched, state.chart.product.source,
                            Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp),
                        )
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize().then(preview)
                            .padding(screenContentPadding()),
                    ) {
                        ChartStatus(state, refresh)
                        ChartPreviewCard(state, fetched, toggle, initial)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartControls(chart: WeatherChart, zone: ZoneId, select: (WeatherChart) -> Unit, close: (() -> Unit)?) {
    when (chart) {
        is GfaForecast -> GfaControls(chart, select, close)
        is SigmetCategory -> SigmetControls(chart, select, close)
        is ProgChart -> ProgChartControls(chart, zone, select, close)
        is IcingForecast -> IcingControls(chart, select, close)
        else -> error("Missing controls for ${chart.product}")
    }
}

@Composable
internal fun ExitFullScreenButton(close: () -> Unit) {
    TooltipIconButton(R.drawable.ic_outline_arrow_back_24, "Exit full screen", onClick = close)
}

@Composable
private fun ChartStatus(state: ChartState<ImageBitmap>, refresh: () -> Unit) {
    val failure = state.status.failure
    val message = when {
        failure != null -> if (state.image == null) failure else "$failure Showing saved chart."
        state.status == ReportStatus.UNAVAILABLE -> if (state.image == null) "Chart unavailable."
            else "No new chart. Showing saved chart."
        else -> return
    }
    RetryMessage(message, refresh)
}

@Composable
private fun ChartFooter(zoom: ChartZoom, fetched: String?, source: String, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val em = with(LocalDensity.current) { MaterialTheme.typography.bodySmall.fontSize.toDp() }
        if (maxWidth >= 152.dp + em * 14) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChartInfo(fetched, source, Modifier.weight(1f))
                ChartZoomControls(zoom, fetched != null)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ChartZoomControls(zoom, fetched != null, Modifier.align(Alignment.CenterHorizontally))
                ChartInfo(fetched, source, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ChartInfo(
    fetched: String?, source: String, modifier: Modifier = Modifier, showFullScreenIcon: Boolean = false,
) {
    val timestamp = @Composable {
        Text(fetched?.let { "Fetched $it" } ?: "Loading chart…", style = MaterialTheme.typography.bodySmall)
    }
    val attribution = @Composable {
        Text(
            source, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (!showFullScreenIcon) {
        Column(modifier) {
            timestamp()
            attribution()
        }
    } else {
        ListItem(
            modifier = modifier.heightIn(min = 48.dp),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            trailingContent = { Icon(painterResource(R.drawable.ic_outline_fullscreen_24), null) },
            supportingContent = attribution,
            content = timestamp,
        )
    }
}

private fun Modifier.fullScreenAction() = semantics {
    role = Role.Button
    onClick(label = "Full screen", action = null)
}

@Composable
private fun ChartLoading(initial: Boolean) {
    if (initial) CircularProgressIndicator() else Text("Loading chart…")
}

@Composable
private fun ChartPreviewCard(state: ChartState<ImageBitmap>, fetched: String?, expand: () -> Unit, initial: Boolean) {
    val image = state.image
    val preview = Modifier.fillMaxWidth().padding(8.dp)
    if (image != null) {
        Card(onClick = expand, modifier = Modifier.fillMaxWidth().fullScreenAction(), colors = weatherCardColors()) {
            Image(image, state.chart.description, preview.aspectRatio(image.width.toFloat() / image.height))
            ChartInfo(fetched, state.chart.product.source, showFullScreenIcon = true)
        }
    } else if (state.loading) {
        Card(Modifier.fillMaxWidth(), colors = weatherCardColors()) {
            Box(preview.aspectRatio(state.chart.product.aspectRatio), contentAlignment = Alignment.Center) {
                ChartLoading(initial)
            }
        }
    }
}

@Composable
private fun WideChartPreview(state: ChartState<ImageBitmap>, expand: () -> Unit, initial: Boolean, modifier: Modifier) {
    if (state.image != null) {
        Surface(onClick = expand, modifier = modifier.fullScreenAction(), color = Color.Transparent) {
            Image(state.image, state.chart.description, Modifier.fillMaxSize())
        }
    } else if (state.loading) {
        Box(modifier, contentAlignment = Alignment.Center) { ChartLoading(initial) }
    }
}

@Composable
private fun ChartImage(state: ChartState<ImageBitmap>, zoom: ChartZoom, initial: Boolean, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (state.image != null) {
            key(zoom) { ZoomableChart(state.image, state.chart.description, zoom, Modifier.fillMaxSize()) }
        } else if (state.loading) {
            ChartLoading(initial)
        }
    }
}
