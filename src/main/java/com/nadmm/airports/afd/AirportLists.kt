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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.ui.extraFilterBarScroll
import com.nadmm.airports.ui.rememberFilterBarScroll
import com.nadmm.airports.ui.scrollingFilterBar
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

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
    val wide = booleanResource(R.bool.airport_wide_layout)
    Box(Modifier.fillMaxSize().windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    )) {
        val ids = favoriteIds
        when {
            ids == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            singlePage != null -> AirportList(singlePage, wide, ids, open, model::setFavorite)
            else -> Column(Modifier.fillMaxSize()) {
                val pager = rememberPagerState(initialPage = if (alwaysNearby || ids.isEmpty()) 0 else 1) { 2 }
                val scope = rememberCoroutineScope()
                LaunchedEffect(pager.settledPage, ids.isNotEmpty()) {
                    onTabChanged(pager.settledPage == 0, ids.isNotEmpty())
                }
                PrimaryTabRow(selectedTabIndex = pager.currentPage) {
                    for ([index, title] in listOf("Nearby", "Favorites").withIndex()) {
                        Tab(
                            selected = pager.currentPage == index,
                            onClick = { scope.launch { pager.animateScrollToPage(index) } },
                            text = { Text(title) },
                        )
                    }
                }
                HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { index ->
                    val page = if (index == 0) model.nearby else model.favorites
                    AirportList(page, wide, ids, open, model::setFavorite)
                }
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
        contentPadding = PaddingValues(bottom = airportListBottomPadding(scroll)),
    ) {
        scrollingFilterBar(scroll, filterScroll) {
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AirportFilters(results, page::select, Modifier.weight(1f))
                    AirportSort(results, page.nearest, page::select, Modifier.weight(1f))
                }
            } else {
                AirportFilters(results, page::select)
                AirportSort(results, page.nearest, page::select)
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

@Composable
private fun airportListBottomPadding(scroll: LazyListState): Dp {
    val minimum = 12.dp
    val density = LocalDensity.current
    val padding by remember(scroll, density) {
        derivedStateOf {
            val layout = scroll.layoutInfo
            val items = layout.visibleItemsInfo
            // Only a list with all its rows in view can need extra scroll range.
            if (items.size < 2 || items.size != layout.totalItemsCount) return@derivedStateOf minimum
            with(density) {
                val overflow = items.sumOf { it.size } + minimum.roundToPx() - layout.viewportSize.height
                minimum + extraFilterBarScroll(items.first().size, overflow).toDp()
            }
        }
    }
    return padding
}

@Composable
private fun AirportFilters(
    results: AirportResults, select: (AirportOptions) -> Unit, modifier: Modifier = Modifier,
) {
    val options = results.options
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (field in AirportField.entries) {
            val value = options.filters[field]
            var expanded by remember { mutableStateOf(false) }
            Box {
                FilterChip(
                    selected = value != null,
                    onClick = { expanded = true },
                    label = { Text(value?.label ?: field.label) },
                    trailingIcon = {
                        if (value == null) {
                            Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), null, Modifier.size(18.dp))
                        } else {
                            Icon(painterResource(R.drawable.ic_cancel_24), "Clear ${field.label.lowercase()} filter",
                                Modifier.size(18.dp).clickable { select(options.choose(field, null)) })
                        }
                    },
                )
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    for ([choice, count] in results.choices.getValue(field)) {
                        DropdownMenuItem(
                            text = { Text("${choice?.label ?: "All"} ($count)") },
                            onClick = {
                                expanded = false
                                select(options.choose(field, choice))
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AirportSort(
    results: AirportResults, nearest: Boolean, select: (AirportOptions) -> Unit, modifier: Modifier = Modifier,
) {
    val options = results.options
    Row(
        modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        var expanded by remember { mutableStateOf(false) }
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(options.order.label)
                Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), "Sort airports")
            }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                for (order in AirportOrder.entries) {
                    if (order == AirportOrder.DISTANCE && !nearest) continue
                    DropdownMenuItem(
                        text = { Text(order.label) },
                        trailingIcon = if (order == options.order) {
                            { Icon(painterResource(R.drawable.ic_outline_check_24), "Selected") }
                        } else null,
                        onClick = {
                            expanded = false
                            select(options.copy(order = order))
                        },
                    )
                }
            }
        }
        val count = results.visible.size
        Text(
            when {
                count != results.total -> "$count of ${results.total} " + if (results.total == 1) "airport" else "airports"
                count == 1 -> "1 airport"
                else -> "$count airports"
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
