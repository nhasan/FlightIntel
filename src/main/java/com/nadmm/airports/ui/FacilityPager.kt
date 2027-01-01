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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.nadmm.airports.R
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapBottomSheet
import com.nadmm.airports.ui.map.mapFeedbackBounds
import com.nadmm.airports.ui.navigation.LocalDrawerOpen

internal class FacilitySheet(val map: FacilityMapState, val id: String, val card: @Composable () -> Unit)

/** The source and controls apply to both pages. Only List allows horizontal paging gestures. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FacilityPager(
    nearby: Boolean,
    choose: ((Boolean) -> Unit)?,
    scroll: LazyListState,
    feedback: Feedback,
    startOnMap: Boolean = false,
    sheet: FacilitySheet? = null,
    toolbar: @Composable (list: Boolean, behavior: TopAppBarScrollBehavior?) -> Unit,
    filters: @Composable () -> Unit = {},
    status: @Composable () -> Unit = {},
    content: @Composable (list: Boolean, active: Boolean, sheetSize: IntSize) -> Unit,
) {
    val pager = rememberPagerState(initialPage = if (startOnMap) 1 else 0) { 2 }
    val behavior = TopAppBarDefaults.pinnedScrollBehavior(scroll, canScroll = { pager.settledPage == 0 })
    val list = pager.currentPage == 0
    val phase by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val showSheet = sheet != null && pager.settledPage == 1 && phase == Lifecycle.State.RESUMED && !LocalDrawerOpen.current
    var sheetSize by remember(sheet?.id, showSheet) { mutableStateOf(IntSize.Zero) }
    Scaffold(
        // Keep the connection attached while a swipe crosses the page midpoint.
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        // Pages handle their own insets so map tiles reach behind the system bars.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    // Use the same threshold on both tabs, even when Sort disappears.
                    val inline = maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                    Column {
                        Box {
                            toolbar(list, behavior.takeIf { list })
                            if (choose != null && inline) {
                                Box(
                                    Modifier.matchParentSize().windowInsetsPadding(TopAppBarDefaults.windowInsets),
                                    contentAlignment = Alignment.Center,
                                ) { FacilitySources(nearby, choose) }
                            }
                        }
                        if (choose != null && !inline) {
                            Box(Modifier.fillMaxWidth().windowInsetsPadding(screenSideInsets),
                                contentAlignment = Alignment.Center) { FacilitySources(nearby, choose) }
                        }
                    }
                }
                filters()
                FlightIntelPagerTabs(pager, listOf("List", "Map"), Modifier.windowInsetsPadding(screenSideInsets))
                status()
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            HorizontalPager(
                pager, Modifier.fillMaxSize(), userScrollEnabled = pager.settledPage == 0,
            ) { index ->
                content(index == 0, pager.settledPage == index, sheetSize)
            }
            if (!showSheet) BoxWithConstraints(Modifier.matchParentSize().windowInsetsPadding(screenInsets)) {
                val placement = if (list) Modifier else {
                    val bounds = mapFeedbackBounds(Rect(0f, 0f, maxWidth.value, maxHeight.value))
                    Modifier.absolutePadding(right = maxWidth - bounds.right.dp, bottom = maxHeight - bounds.bottom.dp)
                }
                FeedbackHost(feedback, Modifier.align(Alignment.BottomCenter).then(placement))
            }
        }
    }
    if (showSheet) {
        MapBottomSheet(
            onDismiss = { sheet.map.dismissSheet(sheet.id) },
            modifier = Modifier.onSizeChanged { sheetSize = it },
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            ) { sheet.card() }
            // The same host moves back to the map if a removal empties Favorites.
            FeedbackHost(feedback)
        }
    }
}

@Composable
private fun FacilitySources(nearby: Boolean, choose: (Boolean) -> Unit) {
    FlightIntelSegmentedButtons(
        options = listOf(true, false), selected = nearby, onSelect = choose,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        icon = {},
    ) { isNearby -> Text(stringResource(if (isNearby) R.string.nearby else R.string.favorites)) }
}
