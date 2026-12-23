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

package com.nadmm.airports.wx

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.isInvisible
import com.google.android.material.appbar.AppBarLayout
import com.nadmm.airports.R
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.views.ImageZoomView
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeatherChartScreen(
    state: ChartState<Bitmap>, localTime: Boolean, select: (WeatherChart) -> Unit, refresh: () -> Unit,
) {
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    val zone = if (localTime) ZoneId.systemDefault() else ZoneId.of("UTC")
    val fetched = state.image?.let { reportTime.format(Instant.ofEpochMilli(state.fetched).atZone(zone)) }
    PullToRefreshBox(
        isRefreshing = state.loading && state.image != null,
        onRefresh = refresh, modifier = Modifier.fillMaxSize(),
    ) {
        ChartLayout(
            state, zone, fetched, select, refresh, fullScreen = false, toggle = { fullScreen = true },
            modifier = Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection())
                .windowInsetsPadding(fragmentInsets),
        )
    }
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
                    state, zone, fetched, select, refresh, fullScreen = true, toggle = close,
                    modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                )
            }
        }
    }
}

@Composable
private fun ChartLayout(
    state: ChartState<Bitmap>, zone: ZoneId, fetched: String?, select: (WeatherChart) -> Unit, refresh: () -> Unit,
    fullScreen: Boolean, toggle: () -> Unit, modifier: Modifier,
) {
    val padding = dimensionResource(R.dimen.item_padding)
    val close = toggle.takeIf { fullScreen }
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
                    if (fetched != null) {
                        ChartInfo(fetched, state.chart.product.source, Modifier.padding(top = 4.dp))
                        if (!fullScreen) {
                            TextButton(onClick = toggle) {
                                Icon(painterResource(R.drawable.ic_outline_fullscreen_24), null)
                                Text("Full screen", Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                }
                if (fullScreen) {
                    ZoomableChart(state, Modifier.weight(1f).fillMaxHeight())
                } else {
                    // The scroll connection lets the station header move out of the way.
                    Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        ChartPreview(
                            state, toggle, Modifier.fillMaxWidth().height(height).fitBelowHeader()
                                .padding(end = padding, top = 4.dp, bottom = 4.dp),
                        )
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.padding(horizontal = padding, vertical = 4.dp)) {
                    ChartControls(state.chart, zone, select, close)
                }
                if (fullScreen) {
                    Box(Modifier.padding(horizontal = padding)) { ChartStatus(state, refresh) }
                    ZoomableChart(state, Modifier.weight(1f).fillMaxWidth())
                    // Keep the chart's viewport the same height while switching charts.
                    if (fetched != null || state.loading) {
                        ChartInfo(fetched, state.chart.product.source, Modifier.padding(horizontal = padding, vertical = 8.dp))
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

// The pager measures each page for a collapsed app bar. Fit the entire landscape
// chart and legend into what is actually visible, even before the first scroll.
@Composable
private fun Modifier.fitBelowHeader(): Modifier {
    val view = LocalView.current
    val bar = remember(view) { view.rootView.findViewById<AppBarLayout>(R.id.appbar) } ?: return this
    var covered by remember(bar) { mutableIntStateOf(bar.totalScrollRange + bar.top) }
    DisposableEffect(bar) {
        val listener = AppBarLayout.OnOffsetChangedListener { layout, offset ->
            covered = layout.totalScrollRange + offset
        }
        bar.addOnOffsetChangedListener(listener)
        onDispose { bar.removeOnOffsetChangedListener(listener) }
    }
    return layout { measurable, constraints ->
        val height = (constraints.maxHeight - covered).coerceIn(0, constraints.maxHeight)
        val chart = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(chart.width, constraints.maxHeight) { chart.placeRelative(0, 0) }
    }
}

@Composable
private fun ChartControls(chart: WeatherChart, zone: ZoneId, select: (WeatherChart) -> Unit, close: (() -> Unit)?) {
    when (chart) {
        is GfaForecast -> GfaControls(chart, select, close)
        is SigmetCategory -> SigmetControls(chart, select, close)
        is ProgChart -> ProgChartControls(chart, zone, select, close)
        is IcingForecast -> IcingControls(chart, select, close)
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
    val message = when (state.status) {
        ReportStatus.FAILED -> if (state.image == null) "Couldn’t fetch chart." else "Refresh failed. Showing saved chart."
        ReportStatus.UNAVAILABLE -> if (state.image == null) "Chart unavailable." else "No new chart. Showing saved chart."
        else -> return
    }
    RetryMessage(message, refresh)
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
private fun ZoomableChart(state: ChartState<Bitmap>, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        // Keep zoom and pan when the coverage area is unchanged.
        key(state.chart.zoomKey) {
            AndroidView(
                factory = { ImageZoomView(it).apply { clipToOutline = true } },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    view.preserveZoomOnResize = state.chart is ProgChart
                    view.isInvisible = state.image == null
                    view.contentDescription = state.chart.description
                    state.image?.let(view::replaceChart)
                },
            )
        }
        if (state.loading) CircularProgressIndicator()
    }
}
