/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import android.location.Location
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.ui.map.MapBottomSheet
import com.nadmm.airports.ui.map.MapControls
import com.nadmm.airports.utils.OsmMaps
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

internal class TfrCamera(val center: GeoPoint, val zoom: Double)

internal class TfrPick(val matches: List<TfrHit>) {
    var page by mutableIntStateOf(0)
    val current get() = matches[page]

    fun validAt(mapped: List<TfrRow>, now: Long) =
        matches.all { it.row in mapped && it.timingAt(now).status != TfrStatus.EXPIRED }
}

/** Retain browsing state across tab switches and rotation without retaining the map view. */
internal class TfrMapState {
    var camera: TfrCamera? = null
    var pick by mutableStateOf<TfrPick?>(null)
    var fitRequest by mutableIntStateOf(0)
        private set

    fun reset(forceFit: Boolean = false) {
        // A new search can return exactly the same rows after the user panned away.
        if (forceFit || camera != null) fitRequest++
        camera = null
        pick = null
    }
}

/** Count each notice once and use only areas relevant to this search and preview. */
internal fun List<TfrRow>.mappedAt(now: Long) = filter { row ->
    row.shapes.any { row.tfr.schedules(it).timingAt(now).status != TfrStatus.EXPIRED }
}

@Composable
internal fun TfrMap(
    activity: ActivityBase,
    mapped: List<TfrRow>,
    airport: String?,
    location: Location?,
    state: TfrMapState,
    now: Long,
) {
    var offlineHeight by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        key(mapped) {
            TfrMapView(activity, Modifier.fillMaxSize(), onOfflineHeight = { offlineHeight = it }, update = {
                updateOverview(state, state.pick?.current, now)
            }) {
                drawOverview(mapped, airport, location?.let(::GeoPoint), state)
            }
        }
        MapControls(
            recenter = { state.reset(forceFit = true) },
            offlineHeight = offlineHeight,
            recenterLabel = if (airport == null) "Fit matching TFRs" else "Fit TFRs near $airport",
            legendLabel = "TFR map legend",
            legend = { TfrLegend(airport, it) },
        )
    }
}

@Composable
internal fun TfrMapSheet(
    activity: ActivityBase, pick: TfrPick, state: TfrListState, dismiss: () -> Unit, open: (Tfr) -> Unit,
) {
    val pager = rememberPagerState(initialPage = pick.page) { pick.matches.size }
    LaunchedEffect(pager.currentPage) { pick.page = pager.currentPage }
    MapBottomSheet(dismiss) {
        if (state.preview != null) TfrPreviewBanner(activity, state.now)
        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f, fill = false),
            // Measure adjacent notices too, so paging between short summaries keeps the arrows steady.
            beyondViewportPageCount = minOf(1, pick.matches.lastIndex),
            verticalAlignment = Alignment.Top,
            userScrollEnabled = pick.matches.size > 1,
        ) { index ->
            val hit = pick.matches[index]
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                state.cachedAt?.let { TfrCacheWarning(activity, it) }
                TfrSummary(activity, hit.row, state.now, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), hit)
            }
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = if (pager.pageCount > 1) Arrangement.SpaceBetween else Arrangement.End,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (pager.pageCount > 1) OverlapControls(pager)
            Button(onClick = { open(pick.matches[pager.currentPage].row.tfr) }) { Text("View details") }
        }
    }
}

@Composable
private fun OverlapControls(pager: PagerState) {
    val scope = rememberCoroutineScope()
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(enabled = pager.currentPage > 0, onClick = {
            scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
        }) {
            Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Previous TFR")
        }
        Text("${pager.currentPage + 1} of ${pager.pageCount}", style = MaterialTheme.typography.labelLarge)
        IconButton(enabled = pager.currentPage < pager.pageCount - 1, onClick = {
            scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
        }) {
            Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Next TFR", Modifier.rotate(180f))
        }
    }
}

private class MapContainer(activity: ActivityBase) : FrameLayout(activity) {
    val map = MapView(activity)
    val renderer = TfrMapRenderer(map, activity)
}

/** Keep the same osmdroid instance through taps, paging and clock changes. */
@Composable
internal fun TfrMapView(
    activity: ActivityBase,
    modifier: Modifier,
    onOfflineHeight: ((Int) -> Unit)? = null,
    update: TfrMapRenderer.() -> Unit = {},
    setup: TfrMapRenderer.() -> Unit,
) {
    val owner = rememberLifecycleOwner()
    AndroidView(
        modifier = modifier,
        factory = { context ->
            OsmMaps.configure(context)
            MapContainer(activity).apply {
                addView(map)
                OsmMaps.setUp(map)
                renderer.setup()
                OsmMaps.showWhenOffline(map, owner)
                if (onOfflineHeight != null) {
                    map.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ -> onOfflineHeight(top) }
                }
                owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onResume(owner: LifecycleOwner) = map.onResume()
                    override fun onPause(owner: LifecycleOwner) = map.onPause()
                    override fun onDestroy(owner: LifecycleOwner) = map.onDetach()
                })
            }
        },
        update = { it.renderer.update() },
    )
}
