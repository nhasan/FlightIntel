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

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.nadmm.airports.R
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
    state: ChartState<Bitmap>, viewport: MutableState<ChartViewport>, localTime: Boolean,
    select: (WeatherChart) -> Unit, refresh: () -> Unit,
) {
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    val preview = rememberSaveableStateHolder()
    val zoom = rememberChartZoom(state, viewport)
    val zone = if (localTime) ZoneId.systemDefault() else ZoneId.of("UTC")
    val fetched = state.image?.let { reportTime.format(Instant.ofEpochMilli(state.fetched).atZone(zone)) }
    if (fullScreen) {
        val close = { fullScreen = false }
        BasicAlertDialog(
            onDismissRequest = close, modifier = Modifier.fillMaxSize(),
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            val view = LocalView.current
            val light = !isSystemInDarkTheme()
            SideEffect {
                (view.parent as? DialogWindowProvider)?.window?.let { window ->
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
            }
            Surface {
                ChartLayout(
                    state, zone, fetched, select, refresh, zoom, toggle = close,
                    modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                )
            }
        }
    } else {
        // Keep the tab's scroll positions without rendering a second chart behind the dialog.
        preview.SaveableStateProvider("inline") {
            PullToRefreshBox(
                // Let the pull indicator retract on release. The progress line stays next to the selectors.
                isRefreshing = false, enabled = !state.loading,
                onRefresh = refresh, modifier = Modifier.fillMaxSize(),
            ) {
                ChartLayout(
                    state, zone, fetched, select, refresh, zoom = null, toggle = { fullScreen = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun ChartLayout(
    state: ChartState<Bitmap>, zone: ZoneId, fetched: String?, select: (WeatherChart) -> Unit, refresh: () -> Unit,
    zoom: ChartZoom?, toggle: () -> Unit, modifier: Modifier,
) {
    val padding = dimensionResource(R.dimen.item_padding)
    val close = toggle.takeIf { zoom != null }
    BoxWithConstraints(modifier) {
        val height = maxHeight
        val wide = maxWidth >= 560.dp && maxWidth > height * 1.2f
        if (wide) {
            // Beside a landscape chart, the selectors leave its full height available for zooming.
            val em = with(LocalDensity.current) { MaterialTheme.typography.labelLarge.fontSize.toDp() }
            // Use the space beside the fitted chart for the selectors on longer phones.
            val spare = (maxWidth - height * state.chart.product.aspectRatio).coerceAtMost(400.dp)
            // Leave room for four forecast hours and the valid time between both arrows.
            val controls = if (state.chart is ProgChart) em * 12 + 128.dp else em * 11 + 96.dp
            val panel = minOf(maxWidth * .46f, maxOf(controls, spare))
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.width(panel).verticalScroll(rememberScrollState())
                        .padding(horizontal = padding, vertical = 4.dp),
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
                    ChartImage(state, zoom, Modifier.weight(1f).fillMaxHeight())
                } else {
                    // Keep the toolbar scrollable even if the fitted image fills the viewport.
                    Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        ChartPreview(
                            state, toggle, Modifier.fillMaxWidth().height(height)
                                .padding(end = padding, top = 4.dp, bottom = 4.dp),
                        )
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                // Keep the chart reachable with enlarged selectors in a short window.
                Column(
                    Modifier.heightIn(max = height * .5f).verticalScroll(rememberScrollState())
                        .padding(horizontal = padding, vertical = 4.dp),
                ) {
                    ChartControls(state.chart, zone, select, close)
                    if (zoom != null) ChartStatus(state, refresh)
                }
                if (zoom != null) {
                    ChartImage(state, zoom, Modifier.weight(1f).fillMaxWidth())
                    if (fetched != null || state.loading) {
                        ChartFooter(
                            zoom, fetched, state.chart.product.source,
                            Modifier.fillMaxWidth().padding(horizontal = padding, vertical = 8.dp),
                        )
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(horizontal = padding).padding(bottom = padding),
                    ) {
                        ChartStatus(state, refresh)
                        val ratio = state.image?.let { it.width.toFloat() / it.height } ?: state.chart.product.aspectRatio
                        Card(Modifier.fillMaxWidth(), colors = weatherCardColors()) {
                            ChartPreview(state, toggle, Modifier.fillMaxWidth().padding(8.dp).aspectRatio(ratio))
                            if (fetched != null) {
                                Row(
                                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = toggle)
                                        .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ChartInfo(fetched, state.chart.product.source, Modifier.weight(1f))
                                    Icon(painterResource(R.drawable.ic_outline_fullscreen_24), "Full screen")
                                }
                            }
                        }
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
    IconButton(onClick = close) {
        Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Exit full screen")
    }
}

@Composable
private fun ChartStatus(state: ChartState<Bitmap>, refresh: () -> Unit) {
    // Reserve the same space during a refresh to keep a zoomed chart still.
    Box(Modifier.fillMaxWidth().height(4.dp)) {
        if (state.loading && state.image != null) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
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
private fun ChartInfo(fetched: String?, source: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(fetched?.let { "Fetched $it" } ?: "Loading chart…", style = MaterialTheme.typography.bodySmall)
        Text(
            source, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChartPreview(state: ChartState<Bitmap>, expand: () -> Unit, modifier: Modifier) {
    if (state.image != null) {
        Image(
            bitmap = state.image.asImageBitmap(), contentDescription = state.chart.description,
            modifier = modifier.clickable(onClickLabel = "Full screen", role = Role.Button, onClick = expand),
        )
    } else if (state.loading) {
        Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

@Composable
private fun ChartImage(state: ChartState<Bitmap>, zoom: ChartZoom, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (state.image != null) {
            key(zoom) { ZoomableChart(state.image, state.chart.description, zoom, Modifier.fillMaxSize()) }
        } else if (state.loading) {
            CircularProgressIndicator()
        }
    }
}
