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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.ui.FacilityList
import com.nadmm.airports.ui.FacilitySortMenu
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.fragmentSideInsets
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.wx.map.WeatherMap
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeatherLists(
    model: WeatherViewModel,
    airportRadius: Int?,
    airportCode: String?,
    alwaysNearby: Boolean,
    navigate: () -> Unit,
    onSourceChanged: (nearby: Boolean, hasFavorites: Boolean) -> Unit,
    savedOnly: () -> Boolean,
    open: (String) -> Unit,
    dial: (String) -> Unit,
) {
    val favoriteIds by model.favoriteIds.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model) {
        model.messages.collectLatest { notice ->
            val result = snackbar.showSnackbar(
                notice.message, actionLabel = notice.removedId?.let { "Undo" },
                duration = if (notice.removedId != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                notice.removedId?.let { model.setFavorite(it, true) }
            }
        }
    }
    val ids = favoriteIds
    if (ids == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val airportOnly = airportRadius != null
    var nearby by rememberSaveable { mutableStateOf(airportOnly || alwaysNearby || ids.isEmpty()) }
    LaunchedEffect(nearby, ids.isNotEmpty()) {
        onSourceChanged(nearby, ids.isNotEmpty())
    }
    val page = if (nearby) model.nearby else model.favorites
    val state by key(page) { page.state.collectAsStateWithLifecycle() }
    val results = state.results?.takeIf { it.ids.isNotEmpty() }
    // The report request belongs to the source. Paging, sorting and map gestures leave it alone.
    if (results != null) {
        LifecycleResumeEffect(page, results.ids) {
            page.loadReports(results.ids, force = false, savedOnly())
            onPauseOrDispose { /* The ViewModel owns in-flight refreshes across rotation. */ }
        }
    }
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()
    val nearbyScroll = rememberLazyListState()
    val favoritesScroll = rememberLazyListState()
    val scroll = if (nearby) nearbyScroll else favoritesScroll
    val toolbar = TopAppBarDefaults.pinnedScrollBehavior(scroll, canScroll = { pager.settledPage == 0 })
    val list = pager.currentPage == 0
    val now = liveTimeMillis()
    val wide = booleanResource(R.bool.facility_wide_layout)
    val refresh = { page.refresh(savedOnly()) }
    val choose: ((Boolean) -> Unit)? = if (airportOnly) null else { source ->
        if (source != nearby) {
            page.map.selectedId = null
            nearby = source
        }
    }

    @Composable
    fun StationCard(row: WeatherRow, popup: Boolean) {
        val id = row.station.id
        WeatherStationCard(row, wide && !popup, now, id in ids, { open(id) }, dial, popup) {
            model.setFavorite(id, it)
        }
    }

    Scaffold(
        // Keep the scroll connection attached while a swipe crosses the page midpoint.
        modifier = Modifier.nestedScroll(toolbar.nestedScrollConnection),
        // Each page handles its own bottom and side insets so the map can extend under the system bars.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                WeatherToolbar(
                    nearby, choose, weatherSubtitle(state.results?.rows?.size, airportCode, airportRadius),
                    navigate, refresh, state.refreshing, toolbar.takeIf { list }, results.takeIf { list },
                    sort = { order ->
                        if (order != results?.order) {
                            page.select(order)
                            scroll.requestScrollToItem(0)
                        }
                    },
                )
                PrimaryTabRow(
                    selectedTabIndex = pager.currentPage,
                    modifier = Modifier.windowInsetsPadding(fragmentSideInsets),
                ) {
                    for ([index, title] in listOf("List", "Map").withIndex()) {
                        Tab(
                            selected = pager.currentPage == index,
                            onClick = { scope.launch { pager.animateScrollToPage(index) } },
                            text = { Text(title) },
                        )
                    }
                }
                if (results != null && (state.cacheOnly || results.failed)) {
                    WeatherWarning(state, results, refresh)
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar, Modifier.windowInsetsPadding(fragmentInsets)) },
    ) { padding ->
        HorizontalPager(
            pager, Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            userScrollEnabled = pager.settledPage == 0,
        ) { index ->
            when {
                results == null -> WeatherEmptyState(state, page)
                index == 0 -> WeatherList(results, scroll, pager.settledPage == 0, state.refreshing, refresh) {
                    StationCard(it, popup = false)
                }
                else -> key(page) {
                    WeatherMap(page.map, state.origin, airportCode, results.rows, now, state.refreshing,
                        active = pager.settledPage == 1) { StationCard(it, popup = true) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeatherToolbar(
    nearby: Boolean, choose: ((Boolean) -> Unit)?, subtitle: String, navigate: () -> Unit,
    refresh: () -> Unit, refreshing: Boolean, behavior: TopAppBarScrollBehavior?,
    sortable: WeatherResults?, sort: (WeatherOrder) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Center the selector in the bar on wide displays. Reserve both action slots even on Map.
        val inline = choose != null && maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Column {
            Box {
                TopAppBar(
                    title = {
                        Text(
                            stringResource(if (choose == null) R.string.nearby_wx else R.string.weather),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = navigate) {
                            if (choose == null) Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Back")
                            else Icon(painterResource(R.drawable.ic_outline_menu_24), stringResource(R.string.drawer_open))
                        }
                    },
                    actions = {
                        if (sortable != null) {
                            FacilitySortMenu(
                                WeatherOrder.entries, sortable.order, WeatherOrder::label,
                                enabled = { it != WeatherOrder.DISTANCE || sortable.hasDistance }, select = sort,
                            ) { expand ->
                                IconButton(
                                    onClick = expand,
                                    modifier = Modifier.semantics { stateDescription = sortable.order.label },
                                ) {
                                    Icon(painterResource(R.drawable.ic_outline_sort_24), "Sort stations")
                                }
                            }
                        }
                        IconButton(onClick = refresh, enabled = !refreshing) {
                            Icon(painterResource(R.drawable.ic_outline_refresh_24), stringResource(R.string.refresh))
                        }
                    },
                    scrollBehavior = behavior,
                )
                if (inline) {
                    Box(Modifier.matchParentSize().windowInsetsPadding(TopAppBarDefaults.windowInsets),
                        contentAlignment = Alignment.Center) {
                        WeatherSources(nearby, choose)
                    }
                }
            }
            if (!inline && choose != null) {
                Box(Modifier.fillMaxWidth().windowInsetsPadding(fragmentSideInsets), contentAlignment = Alignment.Center) {
                    WeatherSources(nearby, choose)
                }
            }
        }
    }
}

@Composable
private fun WeatherWarning(state: WeatherPageState, results: WeatherResults, refresh: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(fragmentSideInsets)
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                state.cacheOnly -> "Mobile data is limited. Showing saved weather only."
                results.hasSaved -> "Refresh failed. Saved reports are marked below."
                else -> "Couldn’t fetch weather for all stations."
            },
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
        )
        if (!state.cacheOnly) TextButton(onClick = refresh, enabled = !state.refreshing) { Text("Retry") }
    }
}

@Composable
private fun WeatherList(
    results: WeatherResults, scroll: LazyListState, selected: Boolean,
    refreshing: Boolean, refresh: () -> Unit, card: @Composable (WeatherRow) -> Unit,
) {
    PullToRefreshBox(refreshing, refresh, Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)) {
        FacilityList(scroll, selected) {
            items(results.rows, key = { it.station.id }) { row ->
                Box(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) { card(row) }
            }
        }
    }
}

@Composable
private fun WeatherSources(nearby: Boolean, choose: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
        for ([index, title] in listOf("Nearby", "Favorites").withIndex()) {
            SegmentedButton(
                selected = nearby == (index == 0), onClick = { choose(index == 0) },
                shape = SegmentedButtonDefaults.itemShape(index, 2), icon = {},
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) { Text(title) }
        }
    }
}

@Composable
private fun WeatherEmptyState(state: WeatherPageState, page: WeatherPage) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        when {
            state.message != null -> {
                Text(state.message, textAlign = TextAlign.Center)
                if (state.retry) Button(onClick = page::retry) { Text("Retry") }
            }
            state.results == null -> CircularProgressIndicator()
            page.nearby -> Text("No weather stations found nearby.")
            else -> {
                Icon(painterResource(R.drawable.ic_outline_favorite_border_24), null,
                    Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                Text("No favorite stations yet", style = MaterialTheme.typography.titleMedium)
                Text("Tap the heart on a station to add it here.", textAlign = TextAlign.Center)
            }
        }
    }
}
