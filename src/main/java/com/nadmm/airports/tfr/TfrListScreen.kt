/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.notams.NotamChange
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.ui.FilterBarScroll
import com.nadmm.airports.ui.FlightIntelPullToRefreshBox
import com.nadmm.airports.ui.FlightPreview
import com.nadmm.airports.ui.FlightTimeChips
import com.nadmm.airports.ui.LoadingPlaceholder
import com.nadmm.airports.ui.NoticeActions
import com.nadmm.airports.ui.NoticeSearchField
import com.nadmm.airports.ui.NoticeToolbar
import com.nadmm.airports.ui.RefreshProgressBar
import com.nadmm.airports.ui.SearchFieldState
import com.nadmm.airports.ui.filterBarOffset
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.navigation.LocalDrawerOpen
import com.nadmm.airports.ui.rememberFilterBarScroll
import com.nadmm.airports.ui.rememberInitialLoad
import com.nadmm.airports.ui.rememberNoticeSearchFocus
import com.nadmm.airports.ui.rememberSearchField
import com.nadmm.airports.ui.revealFraction
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.ui.screenSideInsets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Both entry points share the filters, search results and map for the selected time. */
@Composable
internal fun TfrListScreen(
    activity: ActivityBase,
    model: TfrListViewModel,
    state: TfrListState,
    localTime: Boolean,
    origin: TfrAirport?,
    initialMap: Boolean,
    interactive: Boolean,
    navigate: () -> Unit,
    refresh: () -> Unit,
    switchAirport: ((Boolean, FlightPreview?) -> Unit)?,
    open: (Tfr) -> Unit,
) {
    val search = rememberSearchField()
    search.OnQueryChange { model.mapState.pick = null }
    fun setSearchOpen(show: Boolean) {
        model.mapState.pick = null
        if (show) search.open() else search.close()
    }
    val term = search.query.orEmpty().trim()
    val pager = rememberPagerState(initialPage = if (initialMap) 1 else 0) { 2 }
    val scope = rememberCoroutineScope()
    val scroll = rememberLazyListState()
    val focus = LocalFocusManager.current
    LaunchedEffect(pager.currentPage) {
        if (search.open) focus.clearFocus()
    }
    // Hold the map steady while typing. On the list each edit takes effect immediately.
    var appliedTerm by remember { mutableStateOf(term) }
    LaunchedEffect(term, pager.currentPage) {
        if (term == appliedTerm) return@LaunchedEffect
        if (pager.currentPage == 1 && term.isNotEmpty()) delay(300.milliseconds)
        model.mapState.reset()
        scroll.requestScrollToItem(0)
        appliedTerm = term
    }
    (val now, val rows, val preview) = state
    val initial = rememberInitialLoad(state.loading && rows == null)
    // A preview can outlast every notice. Always leave a way back to Now.
    val airport = origin?.code
    val filterState = remember(airport) {
        if (airport == null) TfrFilterState(activity.applicationContext.flightPreferences)
        else null
    }
    // The next visit has a new baseline, so change filters only live for this visit.
    var changes by rememberSaveable { mutableStateOf(emptySet<NotamChange>()) }
    val showControls = state.loading || !rows.isNullOrEmpty() || preview != null || changes.isNotEmpty()
    val searched = remember(rows, appliedTerm) { rows.orEmpty().matchingText(appliedTerm) }
    val filters = remember(searched, now, filterState?.selected, changes) {
        TfrFilters(searched, now, filterState?.selected.orEmpty(), changes)
    }
    val visible = filters.visible
    // Only resolve mapped areas when the map needs them. The subtitle and renderer share one set.
    val mapped by remember(visible, now) { lazy { visible.mappedAt(now) } }
    val onMap = pager.currentPage == 1
    var highlighted by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(interactive, onMap, rows != null) {
        highlighted = null
        if (interactive && rows != null) {
            val returned = model.takeHighlight()
            if (!onMap && returned != null) {
                highlighted = returned
                delay(2.seconds)
                highlighted = null
            }
        }
    }
    fun dismissOrNavigate() {
        if (search.open) setSearchOpen(false) else navigate()
    }
    BackHandler(enabled = interactive && search.open && !LocalDrawerOpen.current, onBack = ::dismissOrNavigate)

    fun selectTime(selection: FlightPreview?) {
        model.selectTime(selection)
        scroll.requestScrollToItem(0)
    }
    fun resetResults() {
        model.mapState.reset()
        scroll.requestScrollToItem(0)
    }
    fun clearFilters() {
        filterState?.clear()
        changes = emptySet()
        resetResults()
    }
    val range = "within $TFR_RADIUS_NM NM"
    val emptyMessage = when {
        rows.isNullOrEmpty() && state.failed -> "No matching TFRs in the saved data"
        !rows.isNullOrEmpty() -> when {
            appliedTerm.isEmpty() -> "No TFRs match the filters"
            searched.isEmpty() -> "No TFRs match your search"
            else -> "No TFRs match your search and filters"
        }
        preview != null -> "No matching TFRs in this preview. New notices may be published later."
        airport != null -> "No TFRs $range of $airport"
        else -> "No TFRs found"
    }
    val emptyContent = @Composable {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emptyMessage)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!rows.isNullOrEmpty()) {
                    if (appliedTerm.isNotEmpty()) TextButton(onClick = { setSearchOpen(false) }) { Text("Clear search") }
                    if (filters.filterCount > 0) TextButton(onClick = ::clearFilters) { Text("Clear filters") }
                }
                if (preview != null) TextButton(onClick = { selectTime(null) }) { Text("Return to Now") }
            }
        }
    }
    Surface {
        Column(Modifier.fillMaxSize()) {
            TfrListHeader(
                activity, state, airport, search,
                subtitle = state.subtitle(airport != null, visible.size, if (onMap) mapped.size else null),
                onMap = onMap, lifted = !onMap && scroll.canScrollBackward,
                navigate = if (airport == null) navigate else ::dismissOrNavigate,
                setSearchOpen = ::setSearchOpen, refresh = refresh, now = { selectTime(null) },
                switchAirport = switchAirport?.let { switch -> { switch(onMap, model.browse.preview.value) } },
            )

            TfrPages(pager, scroll, showControls, controls = {
                val zone = if (localTime) ZoneId.systemDefault() else null
                FlightTimeChips(preview, zone, layout = { chips ->
                    TfrFilterBar(
                        filters, nationwide = filterState != null,
                        choose = { field, value ->
                            filterState?.choose(field, value)
                            resetResults()
                        },
                        onChanges = {
                            changes = it
                            resetResults()
                        },
                        clearFilters = ::clearFilters,
                        timeChips = chips,
                    )
                }, select = ::selectTime)
            }) { page, inset, filterScroll, indicator ->
                when {
                    rows == null -> Box(
                        Modifier.fillMaxSize(), contentAlignment = Alignment.Center,
                    ) {
                        if (!state.loading) TfrMessage("No saved TFRs are available.", "Try again", refresh)
                        else if (page == pager.currentPage) {
                            LoadingPlaceholder(initial, "Loading TFRs…", indicator)
                        }
                    }
                    page == 1 -> Box(
                        Modifier.fillMaxSize().padding(top = inset), contentAlignment = Alignment.Center,
                    ) {
                        when {
                            visible.isEmpty() -> Box(
                                Modifier.windowInsetsPadding(screenInsets).verticalScroll(rememberScrollState()),
                            ) { emptyContent() }
                            mapped.isEmpty() -> TfrMessage("No TFRs with mapped areas", "View list") {
                                scope.launch { pager.animateScrollToPage(0) }
                            }
                            else -> TfrMap(activity, mapped, origin, model.mapState, now)
                        }
                        if (state.loading && onMap) RefreshProgressBar(Modifier.align(Alignment.TopCenter))
                    }
                    else -> FlightIntelPullToRefreshBox(
                        scroll, state.loading && !onMap, refresh, Modifier.windowInsetsPadding(screenInsets),
                        enabled = !onMap, indicatorModifier = indicator,
                    ) {
                        LazyColumn(
                            state = scroll,
                            modifier = Modifier.fillMaxSize().nestedScroll(filterScroll),
                            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Anchor the top to the filters when a new fix reorders the notices.
                            item(key = "controls", contentType = "controls") { Spacer(Modifier.height(inset)) }
                            if (visible.isEmpty()) item("empty") {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { emptyContent() }
                            }
                            items(visible, key = { requireNotNull(it.tfr.notamId) }) { row ->
                                TfrCard(activity, row, now, highlighted == row.tfr.notamId) { open(row.tfr) }
                            }
                        }
                    }
                }
            }
        }
    }
    val pick = model.mapState.pick
    if (interactive && onMap && pick != null && rows != null) {
        if (pick.validAt(mapped, now)) {
            TfrMapSheet(activity, pick, state, refresh, dismiss = { model.mapState.pick = null }, open)
        } else {
            // A refresh can replace every row object while keeping the selected restriction.
            LaunchedEffect(pick, mapped, now) {
                if (model.mapState.pick === pick) model.mapState.pick = pick.save().resolve(mapped, now)
            }
        }
    }
}

@Composable
private fun TfrListHeader(
    activity: ActivityBase, state: TfrListState, airport: String?, search: SearchFieldState,
    subtitle: String, onMap: Boolean, lifted: Boolean, navigate: () -> Unit,
    setSearchOpen: (Boolean) -> Unit, refresh: () -> Unit, now: () -> Unit, switchAirport: (() -> Unit)?,
) {
    val requester = rememberNoticeSearchFocus(search.open)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth >= 600.dp && maxHeight < 540.dp
        Column {
            NoticeToolbar(
                title = airport?.let { "TFRs near $it" } ?: "TFRs",
                subtitle = subtitle,
                age = state.age(if (state.preview == null) state.now else liveTimeMillis()),
                lifted = lifted, drawer = airport == null, navigate = navigate, switchAirport = switchAirport,
                searchField = if (search.open) {
                    { NoticeSearchField("Search TFRs", search.field, requester) { setSearchOpen(false) } }
                } else null,
            ) {
                NoticeActions(
                    searchOpen = search.open,
                    toggleSearch = { setSearchOpen(!search.open) },
                    refresh = refresh.takeIf { onMap },
                    refreshEnabled = !state.loading,
                )
            }
            if (compact && state.preview != null && state.cachedAt != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { TfrPreviewBanner(activity, state.now, now) }
                    Box(Modifier.weight(1f)) { TfrCacheWarning(activity, state.cachedAt, state.loading, refresh) }
                }
            } else {
                if (state.preview != null) TfrPreviewBanner(activity, state.now, now)
                state.cachedAt?.let { TfrCacheWarning(activity, it, state.loading, refresh) }
            }
        }
    }
}

@Composable
private fun TfrMessage(message: String, action: String, onClick: () -> Unit) {
    Column(
        Modifier.windowInsetsPadding(screenInsets).verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(message)
        Button(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun TfrPages(
    pager: PagerState,
    scroll: LazyListState,
    showControls: Boolean,
    controls: @Composable () -> Unit,
    content: @Composable (page: Int, inset: Dp, filterScroll: FilterBarScroll, indicator: Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val filterScroll = rememberFilterBarScroll(scroll)
    var filterHeight by remember { mutableIntStateOf(0) }
    val height = if (showControls) filterHeight else 0
    val inset = with(LocalDensity.current) { height.toDp() }
    val reveal by filterScroll.revealFraction(keepVisible = pager.currentPage == 1)
    // The list scrolls through its leading spacer. Move the controls together over
    // that space so neither a reversal nor a tab change resizes the list.
    fun offset() = scroll.filterBarOffset(height.toFloat(), reveal)

    Box(Modifier.fillMaxSize().clipToBounds()) {
        Column {
            PrimaryTabRow(
                selectedTabIndex = pager.currentPage,
                modifier = Modifier.windowInsetsPadding(screenSideInsets)
                    .zIndex(1f).graphicsLayer { translationY = height + offset() },
            ) {
                listOf("List", "Map").forEachIndexed { index, title ->
                    Tab(
                        selected = pager.currentPage == index,
                        onClick = { scope.launch { pager.animateScrollToPage(index) } },
                        text = { Text(title) },
                    )
                }
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                // Keep horizontal gestures on Map available for panning and paging through overlaps.
                userScrollEnabled = pager.settledPage == 0,
            ) { page ->
                content(page, inset, filterScroll, Modifier.graphicsLayer { translationY = height + offset() })
            }
        }
        if (showControls) {
            Surface(
                modifier = Modifier.windowInsetsPadding(screenSideInsets).onSizeChanged { filterHeight = it.height }
                    .graphicsLayer { translationY = offset() },
                content = controls,
            )
        }
    }
}
