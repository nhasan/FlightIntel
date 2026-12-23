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

package com.nadmm.airports.afd

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.ui.FacilityFilter
import com.nadmm.airports.ui.FacilityList
import com.nadmm.airports.ui.FacilityListControls
import com.nadmm.airports.ui.FacilitySort
import com.nadmm.airports.ui.FacilitySortMenu
import com.nadmm.airports.ui.fragmentSideInsets
import com.nadmm.airports.ui.rememberFilterBarScroll
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
internal fun rememberAirportSnackbar(model: AirportsViewModel): SnackbarHostState {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model) {
        model.favoriteNotices.collectLatest { notice ->
            val result = snackbar.showSnackbar(
                notice.text, actionLabel = notice.removed?.let { "Undo" },
                duration = if (notice.removed != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                notice.removed?.let { model.setFavorite(it, true) }
            }
        }
    }
    return snackbar
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AirportLists(
    model: AirportsViewModel,
    open: (AirportListDataModel) -> Unit,
    fixedOrigin: String?,
    navigate: () -> Unit,
    search: () -> Unit,
    alwaysNearby: Boolean,
    onTabChanged: (nearby: Boolean, hasFavorites: Boolean) -> Unit,
) {
    val favoriteIds by model.favoriteIds.collectAsStateWithLifecycle()
    val ids = favoriteIds
    if (ids == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val home = fixedOrigin == null
    val pager = rememberPagerState(initialPage = if (!home || alwaysNearby || ids.isEmpty()) 0 else 1) {
        if (home) 2 else 1
    }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.settledPage, ids.isNotEmpty()) {
        onTabChanged(pager.settledPage == 0, ids.isNotEmpty())
    }
    val nearby = model.nearby.state.collectAsStateWithLifecycle().value
    val favorites = if (home) model.favorites.state.collectAsStateWithLifecycle().value else null
    val nearbyScroll = rememberLazyListState()
    val favoritesScroll = rememberLazyListState()
    val selectedNearby = pager.currentPage == 0
    val page = if (selectedNearby) model.nearby else model.favorites
    val scroll = if (selectedNearby) nearbyScroll else favoritesScroll
    val results = (if (selectedNearby) nearby else favorites)?.results
    val toolbar = TopAppBarDefaults.pinnedScrollBehavior(scroll)
    val snackbar = rememberAirportSnackbar(model)

    Scaffold(
        modifier = Modifier.nestedScroll(toolbar.nestedScrollConnection),
        topBar = {
            Column {
                AirportToolbar(
                    title = if (home) stringResource(R.string.airports) else "Nearby Airports",
                    subtitle = listOfNotNull(results?.countLabel, fixedOrigin).joinToString(" · "),
                    home = home, navigate = navigate, search = search, behavior = toolbar,
                ) {
                    if (results != null && results.total > 0) {
                        val options = results.options
                        FacilitySortMenu(
                            page.orders, options.order, AirportOrder::label, enabled = { true },
                            select = { order ->
                                if (order != options.order) {
                                    page.select(options.copy(order = order))
                                    scroll.requestScrollToItem(0)
                                }
                            },
                        ) { expand ->
                            IconButton(
                                onClick = expand,
                                modifier = Modifier.semantics { stateDescription = options.order.label },
                            ) {
                                Icon(painterResource(R.drawable.ic_outline_sort_24), "Sort airports")
                            }
                        }
                    }
                }
                if (home) {
                    PrimaryTabRow(pager.currentPage, Modifier.windowInsetsPadding(fragmentSideInsets)) {
                        for ([index, title] in listOf(R.string.nearby, R.string.favorites).withIndex()) {
                            Tab(
                                selected = pager.currentPage == index,
                                onClick = { scope.launch { pager.animateScrollToPage(index) } },
                                text = { Text(stringResource(title)) },
                            )
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        HorizontalPager(
            pager,
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            beyondViewportPageCount = if (home) 1 else 0,
        ) { index ->
            if (index == 0) {
                AirportList(model.nearby, nearby, nearbyScroll, ids, open, model::setFavorite)
            } else if (favorites != null) {
                AirportList(model.favorites, favorites, favoritesScroll, ids, open, model::setFavorite)
            }
        }
    }
}

@Composable
internal fun AirportList(
    page: AirportPage,
    state: AirportPageState,
    scroll: LazyListState,
    favorites: Set<String>,
    open: (AirportListDataModel) -> Unit,
    setFavorite: (AirportListDataModel, Boolean) -> Unit,
) {
    val wide = booleanResource(R.bool.facility_wide_layout)
    val results = state.results
    val query = state.request?.term
    if (results == null || results.total == 0) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            when {
                state.message != null -> Text(state.message.orEmpty(), textAlign = TextAlign.Center)
                results == null -> CircularProgressIndicator()
                query != null -> Text("No airports found for “$query”.", textAlign = TextAlign.Center)
                page.nearest -> Text("No airports found nearby.")
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(painterResource(R.drawable.ic_outline_favorite_border_24), null,
                        Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("No favorite airports yet", Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium)
                    Text("Tap the heart on an airport to add it here.", textAlign = TextAlign.Center)
                }
            }
        }
        return
    }

    fun select(value: AirportOptions) {
        if (results.options == value) return
        page.select(value)
        scroll.requestScrollToItem(0)
    }
    val filterScroll = rememberFilterBarScroll(scroll, settleLeadingBar = true)
    FacilityList(scroll, filterScroll, controls = {
        val options = results.options
        FacilityListControls(wide, filters = {
            for (field in AirportField.entries) {
                FacilityFilter(
                    field.label, options.filters[field],
                    results.choices.getValue(field).map { it.value to it.count }, AirportFilter::label,
                ) { select(options.choose(field, it)) }
            }
        }, sort = if (query != null) {
            { modifier ->
                FacilitySort(
                    modifier, "airport", results.visible.size,
                    page.orders, options.order, AirportOrder::label, total = results.total,
                ) { select(options.copy(order = it)) }
            }
        } else null)
    }) {
        if (results.visible.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No airports match these filters.")
                    TextButton(onClick = { select(results.options.copy(filters = emptyMap())) }) {
                        Text("Clear filters")
                    }
                }
            }
        }
        items(results.visible, key = { it.siteNumber }) { airport ->
            Box(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                AirportCard(airport, wide, airport.siteNumber in favorites, { open(airport) }) { checked ->
                    setFavorite(airport, checked)
                }
            }
        }
    }
}
