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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.afd.map.AirportMap
import com.nadmm.airports.permissions.LocationPermissionContent
import com.nadmm.airports.permissions.LocationPermissionState
import com.nadmm.airports.permissions.NearbyContent
import com.nadmm.airports.permissions.NotificationPermission
import com.nadmm.airports.permissions.PermissionCoordinator
import com.nadmm.airports.ui.FacilityList
import com.nadmm.airports.ui.FacilityListControls
import com.nadmm.airports.ui.FacilityPager
import com.nadmm.airports.ui.FacilitySort
import com.nadmm.airports.ui.FacilitySortMenu
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.fragmentSideInsets
import com.nadmm.airports.ui.rememberFilterBarScroll
import kotlinx.coroutines.flow.collectLatest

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
    originId: String?,
    fixedRadius: Int?,
    navigate: () -> Unit,
    search: () -> Unit,
    alwaysNearby: Boolean,
    permissions: PermissionCoordinator?,
    onLocationAction: () -> Unit,
    onSourceChanged: (nearby: Boolean, hasFavorites: Boolean) -> Unit,
) {
    val favoriteIds by model.favoriteIds.collectAsStateWithLifecycle()
    val ids = favoriteIds
    if (ids == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val home = fixedRadius == null
    var nearby by rememberSaveable { mutableStateOf(!home || alwaysNearby || ids.isEmpty()) }
    LaunchedEffect(nearby, ids.isNotEmpty()) {
        onSourceChanged(nearby, ids.isNotEmpty())
    }
    val page = if (nearby) model.nearby else model.favorites
    val state by key(page) { page.state.collectAsStateWithLifecycle() }
    val location = permissions?.location?.takeIf { nearby && it != LocationPermissionState.READY }
    if (permissions != null) NotificationPermission(permissions, nearby, loaded = state.results != null)
    val results = state.results?.takeIf { location == null }
    val nearbyScroll = rememberLazyListState()
    val favoritesScroll = rememberLazyListState()
    val scroll = if (nearby) nearbyScroll else favoritesScroll
    val choose: ((Boolean) -> Unit)? = if (!home) null else { source ->
        if (source != nearby) {
            page.map.selectedId = null
            nearby = source
        }
    }
    // A filter can change while the map is offscreen. Do not resurrect a hidden selection later.
    LaunchedEffect(page, results) {
        val site = page.map.selectedId ?: return@LaunchedEffect
        if (results != null && results.visible.none { it.siteNumber == site }) page.map.selectedId = null
    }

    FacilityPager(
        nearby, choose, scroll, rememberAirportSnackbar(model),
        toolbar = { list, behavior ->
            AirportToolbar(
                title = if (home) stringResource(R.string.airports) else "Nearby Airports",
                subtitle = listOfNotNull(results?.countLabel, originId, fixedRadius?.let { "$it NM" })
                    .joinToString(" · "),
                home = home, navigate = navigate, search = search, behavior = behavior,
            ) {
                if (list && results != null && results.total > 0) {
                    val options = results.options
                    FacilitySortMenu(
                        page.orders, options.order, AirportOrder::label, enabled = { true },
                        select = { if (page.sort(it)) scroll.requestScrollToItem(0) },
                    ) { expand ->
                        IconButton(
                            onClick = expand, modifier = Modifier.semantics { stateDescription = options.order.label },
                        ) { Icon(painterResource(R.drawable.ic_outline_sort_24), "Sort airports") }
                    }
                }
            }
        },
        filters = {
            if (results != null && results.total > 0) {
                Box(Modifier.windowInsetsPadding(fragmentSideInsets)) {
                    AirportFilters(results, page, scroll)
                }
            }
        },
    ) { list, active ->
        when {
            location != null -> LocationPermissionContent(location, NearbyContent.AIRPORTS, onLocationAction, search)
            results == null || results.total == 0 ->
                AirportEmptyState(state.message, results == null, nearby, search)
            results.visible.isEmpty() -> Box(
                Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets), contentAlignment = Alignment.Center,
            ) { NoMatchingAirports(page, scroll) }
            list -> Box(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)) {
                AirportList(results, scroll, ids, open, model::setFavorite)
            }
            else -> key(page) {
                AirportMap(page.map, state.origin, originId, results.visible, active) { airport ->
                    AirportCard(airport, false, airport.siteNumber in ids, { open(airport) }, popup = true) {
                        model.setFavorite(airport, it)
                    }
                }
            }
        }
    }
}

@Composable
private fun AirportEmptyState(message: String?, loading: Boolean, nearby: Boolean, search: () -> Unit) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when {
            message != null -> Text(message, textAlign = TextAlign.Center)
            loading -> CircularProgressIndicator()
            nearby -> Text("No airports found nearby.")
            else -> {
                Icon(painterResource(R.drawable.ic_outline_favorite_border_24), null,
                    Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                Text("No favorite airports yet", Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium)
                Text("Tap the heart on an airport to add it here.", textAlign = TextAlign.Center)
            }
        }
        if (!loading) TextButton(onClick = search) { Text(stringResource(R.string.search_hint)) }
    }
}

@Composable
private fun NoMatchingAirports(page: AirportPage, scroll: LazyListState) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("No airports match these filters.")
        TextButton(onClick = {
            page.clearFilters()
            scroll.requestScrollToItem(0)
        }) { Text("Clear filters") }
    }
}

@Composable
private fun AirportFilters(
    results: AirportResults, page: AirportPage, scroll: LazyListState, showSort: Boolean = false,
) {
    val options = results.options
    FacilityListControls(booleanResource(R.bool.facility_wide_layout), filters = {
        for (filter in AirportFilter.entries) {
            val selected = filter in options.filters
            FilterChip(
                selected = selected,
                onClick = {
                    page.toggle(filter)
                    scroll.requestScrollToItem(0)
                },
                label = {
                    // Keep the same width in both states, including while neighboring filters change.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (selected) Icon(painterResource(R.drawable.ic_outline_check_24), null, Modifier.size(18.dp))
                        Text(filter.label)
                    }
                },
                horizontalArrangement = Arrangement.Center,
                contentPadding = PaddingValues(horizontal = if (selected) 10.dp else 22.dp),
            )
        }
    }, sort = if (!showSort) null else {
        { modifier ->
            FacilitySort(
                modifier, "airport", results.visible.size,
                page.orders, options.order, AirportOrder::label, total = results.total,
            ) { if (page.sort(it)) scroll.requestScrollToItem(0) }
        }
    })
}

@Composable
internal fun AirportList(
    results: AirportResults,
    scroll: LazyListState,
    favorites: Set<String>,
    open: (AirportListDataModel) -> Unit,
    setFavorite: (AirportListDataModel, Boolean) -> Unit,
    search: AirportPage? = null,
) {
    val wide = booleanResource(R.bool.facility_wide_layout)
    // Full search results still own their collapsible controls. The other lists use the pinned pager controls.
    val filterScroll = if (search != null) rememberFilterBarScroll(scroll, settleLeadingBar = true) else null
    FacilityList(scroll, filterScroll, controls = if (search == null) null else {
        { AirportFilters(results, search, scroll, showSort = true) }
    }) {
        if (search != null && results.visible.isEmpty()) {
            item { NoMatchingAirports(search, scroll) }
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
