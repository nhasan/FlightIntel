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

package com.nadmm.airports.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.google.android.material.appbar.AppBarLayout
import com.nadmm.airports.R
import kotlinx.coroutines.launch

/** Start the airport list on the user’s preferred tab. */
@Composable
internal fun NearbyAndFavorites(
    alwaysNearby: Boolean,
    hasFavorites: Boolean,
    onTabChanged: (nearby: Boolean, hasFavorites: Boolean) -> Unit,
    content: @Composable (nearby: Boolean, selected: Boolean) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        val pager = rememberPagerState(initialPage = if (alwaysNearby || !hasFavorites) 0 else 1) { 2 }
        val scope = rememberCoroutineScope()
        LaunchedEffect(pager.settledPage, hasFavorites) {
            onTabChanged(pager.settledPage == 0, hasFavorites)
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
            content(index == 0, index == pager.settledPage)
        }
    }
}

@Composable
internal fun FavoriteButton(code: String, favorite: Boolean, onChange: (Boolean) -> Unit) {
    IconToggleButton(checked = favorite, onCheckedChange = onChange) {
        Icon(
            painterResource(if (favorite) R.drawable.ic_outline_favorite_24 else R.drawable.ic_outline_favorite_border_24),
            if (favorite) "Remove $code from favorites" else "Add $code to favorites",
            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// Keep recent cards through reversals. Bound the extra work by the viewport, even on large searches.
internal val facilityListCacheWindow = LazyLayoutCacheWindow(aheadFraction = 0.5f, behindFraction = 0.5f)

@Composable
private fun Modifier.facilityAppBar(scroll: LazyListState, selected: Boolean): Modifier {
    val view = LocalView.current
    val bar = remember(view) { view.rootView.findViewById<AppBarLayout>(R.id.appbar) } ?: return this
    if (!bar.isLiftOnScroll || bar.totalScrollRange > 0) {
        return nestedScroll(rememberNestedScrollInteropConnection())
    }
    // The fixed toolbar just needs the active tab's transitions to and from the top.
    // Forwarding every drag makes AppBarLayout walk the Compose semantics tree on each frame.
    if (selected) {
        DisposableEffect(bar) {
            bar.setLiftable(true)
            onDispose {
                bar.setLiftableOverrideEnabled(false)
                bar.setLifted(false)
            }
        }
        LaunchedEffect(bar, scroll) {
            snapshotFlow { scroll.canScrollBackward }.collect { bar.setLifted(it) }
        }
    }
    return this
}

/**
 * A sticky header stays at index zero in visibleItemsInfo, so Compose never prefetches
 * earlier cards. Overlay the controls and let the list see the actual first visible row.
 */
@Composable
internal fun FacilityList(
    scroll: LazyListState,
    selected: Boolean,
    filterScroll: FilterBarScroll? = null,
    controls: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val movement = if (filterScroll == null) Modifier else {
        val reveal by filterScroll.revealFraction()
        Modifier.graphicsLayer { translationY = scroll.filterBarOffset(size.height, reveal) }
    }
    val bottom = if (filterScroll == null) 12.dp else facilityListBottomPadding(scroll)
    var controlsHeight by remember { mutableIntStateOf(0) }
    Box(
        Modifier.fillMaxSize().clipToBounds()
            .facilityAppBar(scroll, selected)
            .then(if (filterScroll == null) Modifier else Modifier.nestedScroll(filterScroll)),
    ) {
        // Measure first so even the initial layout reserves exactly the height of the controls.
        if (controls != null) Surface(
            Modifier.fillMaxWidth().zIndex(1f).onSizeChanged { controlsHeight = it.height }
                .then(movement)
                // A swipe starting on the controls still scrolls the cards.
                .scrollable(scroll, Orientation.Vertical, reverseDirection = true),
            content = controls,
        )
        LazyColumn(
            state = scroll,
            cacheWindow = facilityListCacheWindow,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottom),
        ) {
            // A stable first item keeps the top anchored when a new favorite sorts first.
            item(key = "controls", contentType = "controls") {
                val height = if (controls == null) 8.dp else with(LocalDensity.current) { controlsHeight.toDp() }
                Spacer(Modifier.height(height))
            }
            content()
        }
    }
}

@Composable
private fun facilityListBottomPadding(scroll: LazyListState): Dp {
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
internal fun FacilityListControls(
    wide: Boolean,
    filters: @Composable RowScope.() -> Unit,
    sort: @Composable (Modifier) -> Unit,
) {
    @Composable
    fun Chips(modifier: Modifier) {
        Row(
            modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = filters,
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Leave enough room for both groups when the user increases the text size.
        val sideBySide = wide && maxWidth >= 520.dp * LocalDensity.current.fontScale
        if (sideBySide) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Chips(Modifier.weight(1f))
                sort(Modifier.weight(1f))
            }
        } else {
            Column {
                Chips(Modifier)
                sort(Modifier)
            }
        }
    }
}

@Composable
internal fun <T : Any> FacilityFilter(
    title: String, selected: T?, choices: List<Pair<T?, Int>>, label: (T) -> String, select: (T?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { expanded = true },
            label = { Text(selected?.let(label) ?: title) },
            trailingIcon = {
                if (selected == null) {
                    Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), null, Modifier.size(18.dp))
                } else {
                    Icon(painterResource(R.drawable.ic_cancel_24), "Clear ${title.lowercase()} filter",
                        Modifier.size(18.dp).clickable { select(null) })
                }
            },
        )
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            for ([choice, count] in choices) {
                DropdownMenuItem(
                    text = { Text("${choice?.let(label) ?: "All"} ($count)") },
                    onClick = {
                        expanded = false
                        select(choice)
                    },
                )
            }
        }
    }
}

@Composable
internal fun <T> FacilitySort(
    modifier: Modifier,
    noun: String,
    count: Int,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    total: Int = count,
    enabled: (T) -> Boolean = { true },
    select: (T) -> Unit,
) {
    Row(
        modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FacilitySortMenu(options, selected, label, enabled, select, Modifier.weight(1f, fill = false)) { expand ->
            TextButton(onClick = expand) {
                Text(label(selected), Modifier.weight(1f, fill = false))
                Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), "Sort ${noun}s")
            }
        }
        val number = if (count == total) "$count" else "$count of $total"
        Text(
            if (total == 1) "$number $noun" else "$number ${noun}s",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Anchor the same checked sort choices to a text button or a toolbar icon. */
@Composable
internal fun <T> FacilitySortMenu(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    enabled: (T) -> Boolean,
    select: (T) -> Unit,
    modifier: Modifier = Modifier,
    button: @Composable (expand: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        button { expanded = true }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            for (order in options) {
                DropdownMenuItem(
                    text = { Text(label(order)) },
                    enabled = enabled(order),
                    trailingIcon = if (order == selected) {
                        { Icon(painterResource(R.drawable.ic_outline_check_24), "Selected") }
                    } else null,
                    onClick = {
                        expanded = false
                        select(order)
                    },
                )
            }
        }
    }
}
