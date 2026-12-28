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

package com.nadmm.airports.afd.chart

import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.afd.AirportSubscreenHeader
import com.nadmm.airports.afd.AirportToolbar
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.map.MapActionSurface
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChartUnavailable(overview: AirportOverview?, back: () -> Unit, search: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column {
            AirportToolbar(stringResource(R.string.airport_charts), null, back, search)
            if (overview != null) AirportSubscreenHeader(overview)
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets).verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                Text("Chart unavailable", style = MaterialTheme.typography.titleMedium)
                Text("Airport coordinates are unavailable.", textAlign = TextAlign.Center)
                Button(onClick = back) { Text("Back") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AirportCharts(
    overview: AirportOverview, viewer: ChartBrowser, window: Window, feedback: Feedback, offline: Boolean,
    finish: () -> Unit, search: () -> Unit, share: (AirportChart) -> Unit,
) {
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    // Let the activity draw the toolbar and receive focus before Chromium's first startup.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { withFrameNanos { ready = true } }
    val back = { if (fullScreen) fullScreen = false else viewer.back(finish) }
    BackHandler(onBack = back)
    if (fullScreen) {
        DisposableEffect(window) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            val previous = bars.systemBarsBehavior
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                bars.show(WindowInsetsCompat.Type.systemBars())
                bars.systemBarsBehavior = previous
            }
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column {
            val failure = viewer.failure
            if (!fullScreen) {
                AirportToolbar(stringResource(R.string.airport_charts), null, back, search) {
                    if (failure == null) {
                        IconButton(onClick = { fullScreen = true }) {
                            Icon(painterResource(R.drawable.ic_outline_fullscreen_24), "Full screen")
                        }
                    }
                    ChartMenu(viewer, share)
                }
                AirportSubscreenHeader(overview)
            }
            if (offline && failure == null) {
                Text(
                    "Offline · New chart areas may not load",
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                )
            }

            // Keep AndroidView at the same call site when either the header or system bars change.
            Box(Modifier.fillMaxSize().imePadding()) {
                if (failure == null) {
                    if (ready) ChartPage(viewer, fullScreen)
                    if (viewer.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    ChartError(failure, viewer::retry, viewer::open)
                }
                val recenter = viewer.onMap && failure == null && !viewer.loading
                if (fullScreen || recenter) {
                    MapActionSurface(
                        Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(end = 12.dp, bottom = 38.dp),
                    ) {
                        Column {
                            if (fullScreen) {
                                IconButton(onClick = back, modifier = Modifier.size(48.dp)) {
                                    Icon(painterResource(R.drawable.ic_outline_fullscreen_exit_24), "Exit full screen")
                                }
                            }
                            if (recenter) {
                                IconButton(onClick = viewer::recenter, modifier = Modifier.size(48.dp)) {
                                    Icon(painterResource(R.drawable.ic_outline_my_location_24), "Recenter on ${overview.airport.code}")
                                }
                            }
                        }
                    }
                }
                val end = if (fullScreen || recenter) 60.dp else 0.dp
                FeedbackHost(
                    feedback, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(fragmentInsets)
                        .padding(end = end, bottom = if (failure == null) 38.dp else 0.dp),
                )
            }
        }
    }
}

@Composable
private fun ChartPage(viewer: ChartBrowser, fullScreen: Boolean) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val safe = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    // The zoom animation and fling finish after finger-up. The layer picker returns window
    // focus instead. Capture once after either event, without polling or intercepting input.
    var gesture by remember { mutableLongStateOf(0) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused, gesture) {
        if (focused) {
            delay(600)
            viewer.capture()
        }
    }
    AndroidView(
        factory = viewer::create,
        modifier = Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Release) gesture++
                }
            }
        },
        onRelease = viewer::release,
        update = { web ->
            if (!viewer.loading && viewer.onMap) {
                fun Int.cssPixels() = with(density) { toDp().value.toInt() }
                web.insetChartControls(
                    safe.getLeft(density, direction).cssPixels(),
                    if (fullScreen) safe.getTop(density).cssPixels() else 0,
                    safe.getRight(density, direction).cssPixels(),
                    safe.getBottom(density).cssPixels(),
                )
            }
        },
    )
}

@Composable
private fun ChartMenu(viewer: ChartBrowser, share: (AirportChart) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_outline_more_vert_24), "More options")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (viewer.onMap) {
                DropdownMenuItem(
                    text = { Text("Share chart link") },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_outline_share_24), null) },
                    onClick = { expanded = false; viewer.share(share) },
                )
            }
            DropdownMenuItem(
                text = { Text("Open in browser") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_outline_open_in_new_24), null) },
                onClick = { expanded = false; viewer.open() },
            )
            if (viewer.failure == null) {
                DropdownMenuItem(
                    text = { Text("Reload") },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_outline_refresh_24), null) },
                    onClick = { expanded = false; viewer.reload() },
                )
            }
        }
    }
}

@Composable
private fun ChartError(failure: ChartFailure, retry: () -> Unit, open: () -> Unit) {
    val message = when (failure) {
        ChartFailure.OFFLINE -> "Connect to the internet to load charts from VFRmap."
        ChartFailure.LOAD -> "VFRmap couldn’t load the chart. Try again or open it in a browser."
        ChartFailure.WEBVIEW -> "Android System WebView is unavailable. Open the chart in a browser."
    }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text("Chart unavailable", style = MaterialTheme.typography.titleMedium)
        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Button(onClick = retry) { Text("Retry") }
        TextButton(onClick = open) { Text("Open in browser") }
    }
}
