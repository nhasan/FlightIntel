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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.permissions.LocationHost
import com.nadmm.airports.permissions.LocationPermissionContent
import com.nadmm.airports.permissions.LocationPermissionState
import com.nadmm.airports.permissions.NearbyContent
import com.nadmm.airports.ui.FacilityList
import com.nadmm.airports.ui.FacilityPager
import com.nadmm.airports.ui.FacilitySortMenu
import com.nadmm.airports.ui.FlightIntelPullToRefreshBox
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.NoticeToolbar
import com.nadmm.airports.ui.RefreshProgressBar
import com.nadmm.airports.ui.ToolbarNavigationIcon
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.dial
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.rememberFavoriteFeedback
import com.nadmm.airports.ui.rememberInitialLoad
import com.nadmm.airports.ui.screenLayout
import com.nadmm.airports.ui.screenSideInsets
import com.nadmm.airports.wx.map.WeatherMap
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeatherLists(
    model: WeatherViewModel,
    fixedOrigin: WeatherOrigin.Fixed?,
    airport: AirportWeatherList?,
    locationHost: LocationHost?,
    alwaysNearby: Boolean,
    navigate: () -> Unit,
    search: (() -> Unit)?,
    savedOnly: () -> Boolean,
    open: (String) -> Unit,
) {
    val favoriteIds by model.actions.favoriteIds.collectAsStateWithLifecycle()
    val feedback = rememberFavoriteFeedback(model.actions)
    val ids = favoriteIds
    if (ids == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val fixed = fixedOrigin != null
    val originId = fixedOrigin?.id
    val fixedRadius = fixedOrigin?.area?.radiusNm
    var nearby by rememberSaveable { mutableStateOf(fixed || alwaysNearby || ids.isEmpty()) }
    val page = if (nearby) model.nearby else model.favorites
    val state by key(page) { page.state.collectAsStateWithLifecycle() }
    locationHost?.ObserveSource(nearby, ids.isNotEmpty(), loaded = state.results != null)
    val location = locationHost?.state?.takeIf { nearby && it != LocationPermissionState.READY }
    val results = state.results?.takeIf { location == null && it.ids.isNotEmpty() }
    val owner = LocalLifecycleOwner.current
    val phase by owner.lifecycle.currentStateAsState()
    val interactive = phase == Lifecycle.State.RESUMED
    // Observe only the visible source. In-flight refreshes stay in the ViewModel through rotation.
    if (location == null) {
        LaunchedEffect(owner, page) {
            owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { page.observeReports(savedOnly) }
        }
    }
    val nearbyScroll = rememberLazyListState()
    val favoritesScroll = rememberLazyListState()
    val scroll = if (nearby) nearbyScroll else favoritesScroll
    val now = liveTimeMillis()
    val wide = screenLayout.isWide
    val refresh = { page.refresh(savedOnly()) }
    var returning by rememberSaveable { mutableStateOf<String?>(null) }
    var highlighted by remember { mutableStateOf<String?>(null) }
    // Wait for a completed Back and the restored rows. Keep the original list position.
    LaunchedEffect(interactive, state.results != null) {
        highlighted = null
        if (interactive && state.results != null) {
            highlighted = returning ?: return@LaunchedEffect
            returning = null
            delay(2.seconds)
            highlighted = null
        }
    }
    val choose: ((Boolean) -> Unit)? = if (fixed) null else { source ->
        if (source != nearby) {
            page.map.selectedId = null
            nearby = source
        }
    }

    fun switchAirport(list: Boolean): (() -> Unit)? {
        val target = airport ?: return null
        return { target.switchAirport(map = !list, order = page.selectedOrder) }
    }

    @Composable
    fun StationCard(row: WeatherRow, popup: Boolean) {
        val id = row.station.id
        WeatherStationCard(
            row, wide && !popup, now, favorite = id in ids,
            open = {
                if (interactive) {
                    if (airport != null && !popup) returning = id
                    open(id)
                }
            },
            dial = feedback::dial, popup = popup, originId = originId, highlighted = !popup && id == highlighted,
        ) { model.actions.setFavorite(id, it) }
    }

    FacilityPager(
        nearby, choose, scroll, feedback, startOnMap = airport?.initial?.map ?: (fixedOrigin?.isStation == true),
        toolbar = { list, behavior ->
            val count = state.results?.rows?.size.takeIf { location == null }
            // Only a populated WeatherList supports pull-to-refresh.
            val listResults = results.takeIf { list }
            @Composable
            fun Actions() = WeatherActions(
                search, refresh.takeIf { location == null && listResults == null },
                canRefresh = !state.refreshing && (results != null || state.retry), sortable = listResults,
            ) { order ->
                if (order != results?.order) {
                    page.select(order)
                    scroll.requestScrollToItem(0)
                }
            }
            if (airport != null && fixedOrigin != null) {
                NoticeToolbar(
                    title = "Weather near ${fixedOrigin.id}",
                    subtitle = nearbyWeatherSubtitle(count, fixedOrigin.area.radiusNm),
                    navigate = navigate, lifted = list && scroll.canScrollBackward,
                    switchAirport = switchAirport(list),
                ) { Actions() }
            } else {
                WeatherToolbar(fixed, weatherSubtitle(count, originId, fixedRadius), navigate, behavior) { Actions() }
            }
        },
        status = {
            if (results != null && (state.cacheOnly || results.failed)) WeatherWarning(state, results, refresh)
        },
    ) { list, active ->
        when {
            location != null -> LocationPermissionContent(location, NearbyContent.WEATHER, locationHost.onAction, search)
            !list && (results != null || airport != null && state.results != null) -> key(page) {
                WeatherMap(
                    page.map, state.origin, originId, results?.rows.orEmpty(), now, state.refreshing && active,
                    active && interactive, airport = airport != null,
                ) {
                    StationCard(it, popup = true)
                }
            }
            results == null -> Box(Modifier.fillMaxSize()) {
                WeatherEmptyState(state, page, active, search, switchAirport(list))
            }
            else -> WeatherList(results, scroll, active, state.refreshing, refresh) { StationCard(it, popup = false) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MissingWeatherOrigin(back: () -> Unit, missingStation: Boolean = false) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (missingStation) R.string.weather else R.string.nearby_wx)) },
                navigationIcon = {
                    ToolbarNavigationIcon(onClick = back)
                },
            )
        },
    ) { padding ->
        InlineFeedback(
            if (missingStation) "The weather station is unavailable."
            else "The selected airport or station location is unavailable.",
            Modifier.padding(padding).padding(horizontal = 16.dp), actionLabel = "Go back", onAction = back,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeatherToolbar(
    fixed: Boolean, subtitle: String, navigate: () -> Unit,
    behavior: TopAppBarScrollBehavior?, actions: @Composable () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                stringResource(if (fixed) R.string.nearby_wx else R.string.weather),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
        subtitle = {
            if (subtitle.isNotBlank()) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        navigationIcon = {
            ToolbarNavigationIcon(drawer = !fixed, onClick = navigate)
        },
        actions = { actions() },
        scrollBehavior = behavior,
    )
}

@Composable
private fun WeatherActions(
    search: (() -> Unit)?, refresh: (() -> Unit)?, canRefresh: Boolean,
    sortable: WeatherResults?, sort: (WeatherOrder) -> Unit,
) {
    if (search != null) {
        TooltipIconButton(
            R.drawable.ic_outline_search_24, stringResource(R.string.search_weather_stations),
            onClick = search,
        )
    }
    if (sortable != null) {
        FacilitySortMenu(
            WeatherOrder.entries, sortable.order, WeatherOrder::label,
            enabled = { it != WeatherOrder.DISTANCE || sortable.hasDistance }, select = sort,
        ) { expand ->
            TooltipIconButton(
                R.drawable.ic_outline_sort_24, "Sort stations",
                modifier = Modifier.semantics { stateDescription = sortable.order.label },
                onClick = expand,
            )
        }
    }
    if (refresh != null) {
        TooltipIconButton(
            R.drawable.ic_outline_refresh_24, stringResource(R.string.refresh),
            enabled = canRefresh, onClick = refresh,
        )
    }
}

@Composable
private fun WeatherWarning(state: WeatherPageState, results: WeatherResults, refresh: () -> Unit) {
    val failure = results.failure ?: "Couldn’t fetch weather for all stations."
    val message = when {
        state.cacheOnly -> "Mobile data is limited. Showing saved weather only."
        results.hasSaved -> "$failure Saved reports are marked below."
        else -> failure
    }
    InlineFeedback(
        message, Modifier.windowInsetsPadding(screenSideInsets).padding(start = 16.dp, end = 8.dp),
        enabled = !state.refreshing, onAction = refresh.takeUnless { state.cacheOnly },
    )
}

@Composable
private fun WeatherList(
    results: WeatherResults, scroll: LazyListState, active: Boolean,
    refreshing: Boolean, refresh: () -> Unit, card: @Composable (WeatherRow) -> Unit,
) {
    FlightIntelPullToRefreshBox(
        scroll, refreshing && active, refresh, Modifier.windowInsetsPadding(screenInsets), enabled = active,
    ) {
        FacilityList(scroll) {
            items(results.rows, key = { it.station.id }) { row ->
                Box(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) { card(row) }
            }
        }
    }
}

@Composable
private fun WeatherEmptyState(
    state: WeatherPageState, page: WeatherPage, active: Boolean, search: (() -> Unit)?, switchAirport: (() -> Unit)?,
) {
    val waiting = state.results == null && state.message == null
    val initial = rememberInitialLoad(waiting, page.nearby)
    if (active && waiting && !initial) RefreshProgressBar()
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(screenInsets).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        when {
            state.message != null -> {
                Text(state.message, textAlign = TextAlign.Center)
                if (state.retry) Button(onClick = page::retry) { Text("Retry") }
            }
            initial -> CircularProgressIndicator()
            waiting -> Text("Loading weather stations…")
            page.nearby -> Text("No weather stations found nearby.")
            else -> {
                Icon(painterResource(R.drawable.ic_outline_favorite_border_24), null,
                    Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                Text("No favorite stations yet", style = MaterialTheme.typography.titleMedium)
                Text("Tap the heart on a station to add it here.", textAlign = TextAlign.Center)
            }
        }
        if (search != null && state.results != null) {
            TextButton(onClick = search) { Text(stringResource(R.string.search_weather_stations)) }
        }
        if (switchAirport != null && state.results != null) {
            TextButton(onClick = switchAirport) { Text("Switch airport") }
        }
    }
}
