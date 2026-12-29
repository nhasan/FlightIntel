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
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.afd.AirportSubscreenHeader
import com.nadmm.airports.afd.AirportToolbar
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.map.MapActionSurface
import com.nadmm.airports.ui.map.MapButton
import com.nadmm.airports.ui.map.MapOfflineBanner
import com.nadmm.airports.ui.screenInsets
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChartUnavailable(
    title: String, overview: AirportOverview?, back: () -> Unit, switch: () -> Unit, retry: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        Column {
            AirportToolbar(title, null, back, switch, switchAirport = true)
            if (overview != null) AirportSubscreenHeader(overview)
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(screenInsets).verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                Text("Chart unavailable", style = MaterialTheme.typography.titleMedium)
                if (overview == null) {
                    Text("Airport data is unavailable.", textAlign = TextAlign.Center)
                    Button(onClick = retry) { Text("Retry") }
                } else {
                    Text("Airport coordinates are unavailable.", textAlign = TextAlign.Center)
                }
                TextButton(onClick = switch) { Text("Switch airport") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AirportCharts(
    title: String, overview: AirportOverview, viewer: ChartBrowser, window: Window, feedback: Feedback,
    offline: Boolean, navigate: () -> Unit, switch: () -> Unit, share: (AirportChart) -> Unit,
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle == Lifecycle.State.RESUMED
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    // Reuse a live chart during Back previews. Only start a new browser after committing the visit.
    var ready by remember(viewer) { mutableStateOf(viewer.hasView) }
    LaunchedEffect(resumed) { if (resumed && !ready) withFrameNanos { ready = true } }
    val page = viewer.navigation
    val failure = viewer.failure
    LaunchedEffect(resumed, ready, viewer, page, viewer.loading, failure) {
        if (resumed && ready && viewer.loading && failure == null) {
            delay(20_000)
            viewer.timeout(page)
        }
    }
    // The toolbar delegates to the host dispatcher. Leave ordinary Back to Navigation 3.
    BackHandler(enabled = resumed && (fullScreen || viewer.canGoBack)) {
        if (fullScreen) fullScreen = false else viewer.back()
    }
    if (fullScreen && resumed) {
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
            if (!fullScreen) {
                AirportToolbar(title, null, navigate, switch, switchAirport = true) {
                    if (failure == null) {
                        IconButton(onClick = { fullScreen = true }) {
                            Icon(painterResource(R.drawable.ic_outline_fullscreen_24), "Full screen")
                        }
                    }
                    ChartMenu(viewer, share)
                }
                AirportSubscreenHeader(overview)
            }
            // A closing picker keyboard must move only the controls, never resize the live chart.
            Box(Modifier.fillMaxSize()) {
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
                                MapButton(R.drawable.ic_outline_fullscreen_exit_24, "Exit full screen") { fullScreen = false }
                            }
                            if (recenter) {
                                MapButton(
                                    R.drawable.ic_outline_fit_screen_24, "Recenter on ${overview.airport.code}",
                                    onClick = viewer::recenter,
                                )
                            }
                        }
                    }
                }
                val end = if (fullScreen || recenter) 60.dp else 0.dp
                val messages = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(screenInsets)
                    .padding(end = end, bottom = if (failure == null) 38.dp else 0.dp)
                // Resizing the map on network changes shifts the provider's saved center.
                if (offline && failure == null && feedback.host.currentSnackbarData == null) {
                    Box(messages.padding(horizontal = 12.dp).widthIn(max = 400.dp).clip(MaterialTheme.shapes.medium)) {
                        MapOfflineBanner("Offline · New chart areas may not load")
                    }
                }
                FeedbackHost(feedback, messages)
            }
        }
    }
}

@Composable
private fun ChartPage(viewer: ChartBrowser, fullScreen: Boolean) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val safe = WindowInsets.safeDrawing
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
        factory = viewer::attach,
        modifier = Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Release) gesture++
                }
            }
        },
        onRelease = viewer::detach,
        update = { holder ->
            if (!viewer.loading && viewer.onMap) {
                fun Int.cssPixels() = with(density) { toDp().value.toInt() }
                (holder.getChildAt(0) as? WebView)?.insetChartControls(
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
        ChartFailure.TIMEOUT -> "VFRmap took too long to load. Try again or open it in a browser."
        ChartFailure.WEBVIEW -> "Android System WebView is unavailable. Open the chart in a browser."
    }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(screenInsets).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text("Chart unavailable", style = MaterialTheme.typography.titleMedium)
        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Button(onClick = retry) { Text("Retry") }
        TextButton(onClick = open) { Text("Open in browser") }
    }
}
