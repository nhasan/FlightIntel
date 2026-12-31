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

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapBottomSheet
import com.nadmm.airports.ui.map.MapContainer
import com.nadmm.airports.ui.map.MapControls
import com.nadmm.airports.ui.map.MapViewport
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint

internal class TfrCamera(val center: GeoPoint, val zoom: Double)

internal class TfrPick(val matches: List<TfrHit>) {
    var page by mutableIntStateOf(0)
    val current get() = matches[page]

    fun validAt(mapped: List<TfrRow>, now: Long) = matches.all { hit ->
        hit.row in mapped && hit.shapes.all { hit.row.tfr.schedules(it).timingAt(now).status != TfrStatus.EXPIRED }
    }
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
    origin: TfrAirport?,
    state: TfrMapState,
    now: Long,
) {
    val airport = origin?.code
    val symbols = rememberTfrOverviewRenderer(airport)
    MapControls(
        recenter = { state.reset(forceFit = true) },
        recenterLabel = if (airport == null) "Fit matching TFRs" else "Fit TFRs near $airport",
        legendLabel = "TFR map legend",
        legend = { TfrLegend(airport, symbols, it) },
        // A time change can reorder equal-distance rows without changing any geometry.
        mapKey = remember(mapped, symbols, origin) { Triple(mapped.toSet(), symbols, origin) },
        factory = { _, viewport ->
            TfrMapView(activity, viewport).apply {
                renderer.drawOverview(mapped, origin?.location?.let(::GeoPoint), state, symbols)
            }
        },
        update = { it.renderer.updateOverview(state, state.pick?.current, now) },
    )
}

@Composable
internal fun TfrDetailMap(
    activity: ActivityBase, row: TfrRow, now: Long, state: FacilityMapState,
    focused: TfrArea?, recenter: () -> Unit, onAreas: (List<TfrArea>) -> Unit,
) {
    val select by rememberUpdatedState(onAreas)
    val symbols = rememberTfrDetailRenderer()
    MapControls(
        recenter = recenter, recenterLabel = "Fit all TFR areas",
        legendLabel = "TFR area legend", legend = { TfrDetailLegend(symbols, it) },
        mapKey = remember(row.tfr, symbols) { row.tfr to symbols },
        factory = { _, viewport ->
            TfrMapView(activity, viewport).apply { renderer.drawDetail(row, state, symbols) { select(it) } }
        },
        update = { it.renderer.updateDetail(now, focused) },
    )
}

@Composable
internal fun TfrMapSheet(
    activity: ActivityBase, pick: TfrPick, state: TfrListState, retry: () -> Unit,
    dismiss: () -> Unit, open: (Tfr) -> Unit,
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
                state.cachedAt?.let { TfrCacheWarning(activity, it, state.loading, retry) }
                TfrSummary(activity, hit.row, state.now, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), hit)
            }
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = if (pager.pageCount > 1) Arrangement.SpaceBetween else Arrangement.End,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (pager.pageCount > 1) OverlapControls(pager)
            Button(onClick = {
                pick.page = pager.currentPage
                open(pick.current.row.tfr)
            }) { Text("View details") }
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

@SuppressLint("ViewConstructor")
private class TfrMapView(activity: ActivityBase, viewport: MapViewport) : MapContainer(activity, viewport) {
    val renderer = TfrMapRenderer(this, activity)
}
