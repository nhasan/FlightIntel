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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.ui.FacilitySort
import com.nadmm.airports.ui.NearbyAndFavorites
import com.nadmm.airports.ui.liveTimeMillis
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun WeatherLists(
    model: WeatherViewModel,
    singlePage: Boolean,
    alwaysNearby: Boolean,
    onTabChanged: (nearby: Boolean, hasFavorites: Boolean) -> Unit,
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
    val now = liveTimeMillis()
    Box(Modifier.fillMaxSize().windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    )) {
        val ids = favoriteIds
        when {
            ids == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            singlePage -> WeatherList(model.nearby, true, ids, now, savedOnly, open, dial, model::setFavorite)
            else -> NearbyAndFavorites(alwaysNearby, ids.isNotEmpty(), onTabChanged) { nearby, selected ->
                val page = if (nearby) model.nearby else model.favorites
                WeatherList(page, selected, ids, now, savedOnly, open, dial, model::setFavorite)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun WeatherList(
    page: WeatherPage, selected: Boolean, favorites: Set<String>, now: Long,
    savedOnly: () -> Boolean, open: (String) -> Unit, dial: (String) -> Unit, setFavorite: (String, Boolean) -> Unit,
) {
    val state by page.state.collectAsStateWithLifecycle()
    val results = state.results
    if (results == null || results.ids.isEmpty()) {
        WeatherEmptyState(state, page)
        return
    }
    if (selected) {
        LifecycleResumeEffect(page, results.ids) {
            page.loadReports(results.ids, force = false, savedOnly())
            onPauseOrDispose { /* In-flight refreshes belong to the ViewModel across rotation. */ }
        }
    }
    val wide = booleanResource(R.bool.facility_wide_layout)
    val scroll = key(results.order) { rememberLazyListState() }
    val refresh = { page.loadReports(results.ids, force = true, savedOnly()) }
    Column(Modifier.fillMaxSize()) {
        if (state.cacheOnly || results.failed) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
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
        PullToRefreshBox(state.refreshing, refresh, Modifier.fillMaxSize()) {
            LazyColumn(
                state = scroll,
                modifier = Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                // A stable first item keeps the list at the top when a new station sorts first.
                stickyHeader(key = "weather-sort") {
                    Surface(Modifier.fillMaxWidth()) {
                        FacilitySort(
                            Modifier, "station", results.rows.size, WeatherOrder.entries, results.order,
                            WeatherOrder::label, enabled = { it != WeatherOrder.DISTANCE || results.hasDistance },
                            select = page::select,
                        )
                    }
                }
                items(results.rows, key = { it.station.id }) { row ->
                    val id = row.station.id
                    Box(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                        WeatherStationCard(row, wide, now, id in favorites, { open(id) }, dial) {
                            setFavorite(id, it)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherEmptyState(state: WeatherPageState, page: WeatherPage) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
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
