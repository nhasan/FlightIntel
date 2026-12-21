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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.ui.FacilityFilter
import com.nadmm.airports.ui.FacilityListControls
import com.nadmm.airports.ui.FacilitySort
import com.nadmm.airports.ui.NearbyAndFavorites
import com.nadmm.airports.ui.facilityListBottomPadding
import com.nadmm.airports.ui.rememberFilterBarScroll
import com.nadmm.airports.ui.scrollingFilterBar
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun AirportLists(
    model: AirportsViewModel,
    open: (AirportListDataModel) -> Unit,
    singlePage: AirportPage?,
    alwaysNearby: Boolean = false,
    onTabChanged: (nearby: Boolean, hasFavorites: Boolean) -> Unit = { _, _ -> },
) {
    val favoriteIds by model.favoriteIds.collectAsStateWithLifecycle()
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
    val wide = booleanResource(R.bool.facility_wide_layout)
    Box(Modifier.fillMaxSize().windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    )) {
        val ids = favoriteIds
        when {
            ids == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            singlePage != null -> AirportList(singlePage, wide, ids, open, model::setFavorite)
            else -> NearbyAndFavorites(alwaysNearby, ids.isNotEmpty(), onTabChanged) { nearby, _ ->
                val page = if (nearby) model.nearby else model.favorites
                AirportList(page, wide, ids, open, model::setFavorite)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun AirportList(
    page: AirportPage,
    wide: Boolean,
    favorites: Set<String>,
    open: (AirportListDataModel) -> Unit,
    setFavorite: (AirportListDataModel, Boolean) -> Unit,
) {
    val state by page.state.collectAsStateWithLifecycle()
    val results = state.results
    val query = state.query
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

    // Deliberate changes restart at the top. Stable site numbers keep the same row on a new fix.
    val scroll = key(query, results.options) { rememberLazyListState() }
    val filterScroll = rememberFilterBarScroll(scroll, settleLeadingBar = true)
    LazyColumn(
        state = scroll,
        modifier = Modifier.fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection()).nestedScroll(filterScroll),
        contentPadding = PaddingValues(bottom = facilityListBottomPadding(scroll)),
    ) {
        scrollingFilterBar(scroll, filterScroll) {
            val options = results.options
            FacilityListControls(wide, filters = {
                for (field in AirportField.entries) {
                    FacilityFilter(
                        field.label, options.filters[field],
                        results.choices.getValue(field).map { it.value to it.count }, AirportFilter::label,
                    ) { page.select(options.choose(field, it)) }
                }
            }) { modifier ->
                FacilitySort(
                    modifier, "airport", results.visible.size,
                    AirportOrder.entries.filter { page.nearest || it != AirportOrder.DISTANCE },
                    options.order, AirportOrder::label, total = results.total,
                ) { page.select(options.copy(order = it)) }
            }
        }
        if (results.visible.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No airports match these filters.")
                    TextButton(onClick = { page.select(results.options.copy(filters = emptyMap())) }) {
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
