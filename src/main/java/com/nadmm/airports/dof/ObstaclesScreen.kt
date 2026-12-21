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

import android.location.Location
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import kotlinx.coroutines.launch
import org.osmdroid.util.BoundingBox

@Composable
internal fun ObstaclesScreen(
    nearby: NearbyObstacles?,
    message: String?,
    position: Location?,
    placeName: String?,
    map: ObstacleMapState,
    filters: Map<ObstacleField, String>,
    order: ObstacleOrder,
    onChoose: (ObstacleField, String?) -> Unit,
    onSort: (ObstacleOrder) -> Unit,
    onViewport: (BoundingBox) -> Unit,
) {
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()
    val status = when {
        nearby == null -> message ?: "Obstacles appear here once your location is known."
        nearby.results.inView == 0 -> "No obstacles in view"
        nearby.obstacles.isEmpty() -> "No obstacles match the filters"
        else -> null
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    )) {
        FilterBar(filters, nearby?.results?.choices.orEmpty(), onChoose)
        PrimaryTabRow(selectedTabIndex = pager.currentPage) {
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
            if (page == 0) {
                ObstacleMap(nearby, status, position, placeName, map, pager.settledPage == 0, onViewport)
            } else if (nearby == null || status != null) {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(status.orEmpty())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    SortBar(order, placeName, onSort)
                    // Reset only for a deliberate change of filters or ordering.
                    val scroll = key(nearby.results.selected, nearby.order) { rememberLazyListState() }
                    // At the top show the new leader after a pan or zoom. Elsewhere keep the row by ID.
                    val firstId = nearby.listRows.first().id
                    val atTop = remember(scroll, firstId) {
                        scroll.firstVisibleItemIndex == 0 && scroll.firstVisibleItemScrollOffset == 0
                    }
                    LaunchedEffect(scroll, firstId) {
                        if (atTop) scroll.requestScrollToItem(0)
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()),
                        state = scroll,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(nearby.listRows, key = { it.id }) { row ->
                            val details = remember(nearby, row) { nearby.describe(row) }
                            ObstacleCard(details, row in nearby.highlights.near, nearby.order) {
                                map.select(row)
                                scope.launch { pager.animateScrollToPage(0) }
                            }
                        }
                    }
                }
            }
        }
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
                            Icon(painterResource(R.drawable.ic_cancel_24),
                                "Clear ${field.title.lowercase()} filter",
                                Modifier.size(18.dp).clickable { onChoose(field, null) })
                        }
                    },
                )
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    for ([key, label, count] in choices[field].orEmpty()) {
                        DropdownMenuItem(
                            text = { Text("$label ($count)") },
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

@Composable
private fun SortBar(order: ObstacleOrder, placeName: String?, onSort: (ObstacleOrder) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        var expanded by remember { mutableStateOf(false) }
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(order.title)
                Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), "Sort obstacles")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                for (choice in ObstacleOrder.entries) {
                    DropdownMenuItem(
                        text = { Text(choice.title) },
                        trailingIcon = if (choice == order) {
                            { Icon(painterResource(R.drawable.ic_outline_check_24), "Selected") }
                        } else null,
                        onClick = {
                            expanded = false
                            onSort(choice)
                        },
                    )
                }
            }
        }
        Text(
            placeName?.let { "From ${it.substringBefore(" - ")}" } ?: "From your location",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
