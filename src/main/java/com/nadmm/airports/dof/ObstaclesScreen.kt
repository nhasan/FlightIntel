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

package com.nadmm.airports.dof

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportRoute
import com.nadmm.airports.afd.AirportSortAction
import com.nadmm.airports.afd.AirportToolbar
import com.nadmm.airports.permissions.LocationHost
import com.nadmm.airports.permissions.LocationPermissionContent
import com.nadmm.airports.permissions.LocationPermissionState
import com.nadmm.airports.permissions.NearbyContent
import com.nadmm.airports.ui.FacilityList
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.NoticeToolbar
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.ui.screenSideInsets
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ObstaclesScreen(
    model: NearbyObstaclesViewModel,
    airport: ObstacleSource.Airport?,
    host: LocationHost?,
    navigate: () -> Unit,
    downloads: () -> Unit,
    onFilters: (Map<ObstacleField, String>) -> Unit,
) {
    val nearby = model.nearby.collectAsStateWithLifecycle().value
    val position by model.position.collectAsStateWithLifecycle()
    val map = model.map
    val selected = map.selected
    var sheetHeight by remember(selected) { mutableIntStateOf(0) }
    val filters = model.filters
    val order = model.order
    val pager = rememberPagerState(initialPage = if (airport?.initial?.list == true) 1 else 0) { 2 }
    val scope = rememberCoroutineScope()
    val onList = pager.currentPage == 1
    val prompt = host?.state?.takeUnless { it == LocationPermissionState.READY }
    val problem = model.problem
    val results = nearby?.results?.takeIf { prompt == null && problem == null }
    // Only a new sort or filter starts at the top. A temporary loss of position can remove all rows.
    val scroll = rememberLazyListState()
    val behavior = TopAppBarDefaults.pinnedScrollBehavior(scroll, canScroll = { pager.settledPage == 1 })
    fun filter(next: Map<ObstacleField, String>) {
        if (next == filters) return
        scroll.requestScrollToItem(0)
        onFilters(next)
    }
    val status = when {
        results == null -> "Loading obstacles…"
        results.inView == 0 -> "No obstacles in view"
        results.filteredEmpty -> "No obstacles match the filters"
        else -> null
    }
    val clearFilters: (() -> Unit)? = if (results?.filteredEmpty == true) {
        { filter(emptyMap()) }
    } else null
    val sort = @Composable {
        if (onList) {
            val selected = order.takeIf { status == null }
            AirportSortAction("Sort obstacles", ObstacleOrder.entries, selected, ObstacleOrder::title) {
                if (it != order) {
                    scroll.requestScrollToItem(0)
                    model.sort(it)
                }
            }
        }
    }
    Surface {
        Column(Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection)) {
            if (airport != null) {
                // Reserve space for Sort on both tabs so switching pages keeps the same title.
                val width = LocalWindowInfo.current.containerDpSize.width
                val compact = width < 160.dp + 218.dp * LocalDensity.current.fontScale
                AirportToolbar(
                    title = if (compact) "${airport.code} obstacles" else "Obstacles near ${airport.code}",
                    titleAutoSize = if (compact) remember { TextAutoSize.StepBased(14.sp, 19.sp, 1.sp) } else null,
                    subtitle = results?.countLabel, navigate = navigate, switchAirport = true,
                    search = { airport.switch(AirportRoute.Obstacles(onList, order, map.zoom.takeIf { it > 0.0 })) },
                    behavior = behavior.takeIf { onList }, actions = sort,
                )
            } else {
                NoticeToolbar(
                    "Obstacles", results?.countLabel, navigate, drawer = true, lifted = onList && scroll.canScrollBackward,
                ) { sort() }
            }
            if (prompt == null) Box(Modifier.windowInsetsPadding(screenSideInsets)) {
                FilterBar(filters, results?.choices.orEmpty()) { field, value ->
                    filter(if (value == null) filters - field else filters + (field to value))
                }
            }
            PrimaryTabRow(
                selectedTabIndex = pager.currentPage,
                modifier = Modifier.windowInsetsPadding(screenSideInsets),
            ) {
                for ([index, name] in listOf("Map", "List").withIndex()) {
                    Tab(
                        selected = pager.currentPage == index,
                        onClick = { scope.launch { pager.animateScrollToPage(index) } },
                        text = { Text(name) },
                    )
                }
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                // The map still supplies the list's viewport as the position moves.
                beyondViewportPageCount = 1,
                userScrollEnabled = pager.settledPage == 1,
            ) { page ->
                if (prompt != null) {
                    LocationPermissionContent(prompt, NearbyContent.OBSTACLES, host.onAction)
                } else if (problem != null) {
                    Column(
                        Modifier.fillMaxSize().windowInsetsPadding(screenInsets).padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        InlineFeedback(problem.message, onAction = model::retry)
                        TextButton(onClick = downloads) { Text("Downloads") }
                    }
                } else if (page == 0) {
                    ObstacleMap(
                        nearby, status, clearFilters, position, airport, map, model.refreshing,
                        sheetHeight, model::onViewportChanged,
                    )
                } else if (status != null) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(screenInsets).padding(16.dp),
                        contentAlignment = Alignment.Center) {
                        ObstacleStatus(status, clearFilters)
                    }
                } else if (nearby != null) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(screenInsets).padding(horizontal = 12.dp)) {
                        FacilityList(scroll) {
                            items(nearby.listRows, key = { it.id }) { row ->
                                val details = remember(nearby, row) { nearby.describe(row) }
                                ObstacleCard(details, row in nearby.highlights.near, nearby.order) {
                                    map.selected = row
                                    scope.launch { pager.animateScrollToPage(0) }
                                }
                            }
                        }
                        if (model.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
    if (prompt == null && pager.settledPage == 0 && selected != null && nearby != null) {
        val details = remember(nearby, selected) { nearby.describe(selected) }
        ObstacleSheet(details, selected in nearby.highlights.near, Modifier.onSizeChanged { sheetHeight = it.height }) {
            map.selected = null
        }
    }
}

@Composable
internal fun ObstacleStatus(message: String, clearFilters: (() -> Unit)?) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        if (clearFilters != null) TextButton(onClick = clearFilters) { Text("Clear filters") }
    }
}

@Composable
private fun FilterBar(
    selected: Map<ObstacleField, String>,
    choices: Map<ObstacleField, List<ObstacleChoice>>,
    onChoose: (ObstacleField, String?) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (field in ObstacleField.entries) {
            val value = selected[field]
            var expanded by remember { mutableStateOf(false) }
            Box {
                FilterChip(
                    enabled = field in choices,
                    selected = value != null,
                    onClick = { expanded = true },
                    label = { Text(value?.let(field::label) ?: field.title) },
                    trailingIcon = {
                        if (value == null) {
                            Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24),
                                "Choose ${field.title.lowercase()}", Modifier.size(18.dp))
                        } else {
                            IconButton(onClick = { onChoose(field, null) }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    painterResource(R.drawable.ic_cancel_24), "Clear ${field.title.lowercase()} filter",
                                    Modifier.size(20.dp),
                                )
                            }
                        }
                    },
                )
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    for ([key, label, count] in choices[field].orEmpty()) {
                        DropdownMenuItem(
                            text = { Text("$label ($count)") },
                            trailingIcon = if (key == selected[field]) {
                                { Icon(painterResource(R.drawable.ic_outline_check_24), "Selected") }
                            } else null,
                            onClick = {
                                expanded = false
                                onChoose(field, key)
                            },
                        )
                    }
                }
            }
        }
    }
}
