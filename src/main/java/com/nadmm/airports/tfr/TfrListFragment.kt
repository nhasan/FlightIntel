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

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.MenuProvider
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.preference.PreferenceManager
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.ui.FlightTimeChips
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.ui.filterBarOffset
import com.nadmm.airports.ui.rememberFilterBarScroll
import com.nadmm.airports.ui.revealFraction
import kotlinx.coroutines.launch
import java.time.ZoneId

/** The drawer and Airport Info open the same tabs with different search scopes. */
class TfrListFragment : FragmentBase() {
    private val model: TfrListViewModel by viewModels()
    override val scrollsAppBar = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?) =
        composeView {
            val state by model.state.collectAsStateWithLifecycle()
            TfrScreen(state)
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setActionBarTitle(model.airport?.let { "TFRs near $it" } ?: "TFR List", "Loading…")
        requireActivity().addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menu.add(R.string.refresh).apply {
                    setIcon(R.drawable.ic_outline_refresh_24)
                    setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                    setOnMenuItemClickListener {
                        model.refresh()
                        true
                    }
                }
            }
            override fun onMenuItemSelected(menuItem: MenuItem) = false
        }, viewLifecycleOwner)
    }

    private fun open(tfr: Tfr, state: TfrListState) {
        val intent = Intent(requireContext(), TfrDetailActivity::class.java)
            .putExtra(TfrListActivity.EXTRA_TFR, tfr)
        if (state.preview != null) intent.putExtra(TfrListActivity.EXTRA_PREVIEW_AT, state.now)
        state.cachedAt?.let { intent.putExtra(TfrListActivity.EXTRA_CACHED_AT, it) }
        startActivity(intent)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun TfrScreen(state: TfrListState) {
        val pager = rememberPagerState { 2 }
        val scope = rememberCoroutineScope()
        val scroll = rememberLazyListState()
        val filterScroll = rememberFilterBarScroll(scroll)
        (val now, val rows, val preview) = state
        // A preview can outlast every notice. Always leave a way back to Now.
        val showControls = !rows.isNullOrEmpty() || preview != null
        val airport = model.airport
        val filterState = remember(airport) {
            if (airport == null) TfrFilterState(PreferenceManager.getDefaultSharedPreferences(applicationContext))
            else null
        }
        val filters = remember(rows, now, filterState?.selected) {
            if (filterState == null || rows == null) null
            else TfrFilters(rows, now, filterState.selected)
        }
        val visible = filters?.visible ?: rows.orEmpty()
        val chooseFilter: (TfrField, String?) -> Unit = { field, value ->
            filterState?.choose(field, value)
            model.mapState.reset()
            scroll.requestScrollToItem(0)
        }
        val range = "within $TFR_RADIUS_NM NM"
        val emptyMessage = when {
            rows.isNullOrEmpty() && state.failed -> "No matching TFRs in the saved data"
            !rows.isNullOrEmpty() -> "No TFRs match the filters"
            preview != null -> "No matching TFRs in this preview. New notices may be published later."
            airport != null -> "No TFRs $range of $airport"
            else -> "No TFRs found"
        }
        LaunchedEffect(rows, visible, state.failed) {
            val count = "${visible.size} ${if (visible.size == 1) "TFR" else "TFRs"}"
            setActionBarSubtitle(when {
                rows == null -> if (state.failed) "Couldn't load TFRs" else "Loading…"
                rows.isEmpty() && state.failed -> "Saved data only"
                airport != null -> "$count $range"
                visible.size < rows.size -> "${visible.size} of ${rows.size} ${if (rows.size == 1) "TFR" else "TFRs"}"
                else -> "$count found"
            })
        }
        var filterHeight by remember { mutableIntStateOf(0) }
        val height = if (showControls) filterHeight else 0
        val inset = with(LocalDensity.current) { height.toDp() }
        val reveal by filterScroll.revealFraction(keepVisible = pager.currentPage == 1)
        // The list scrolls through its top padding. Move the controls together over
        // that space so neither a reversal nor a tab change resizes the list.
        fun offset() = scroll.filterBarOffset(height.toFloat(), reveal)

        Box(Modifier.fillMaxSize().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        ).clipToBounds()) {
            Column {
                Column(Modifier.zIndex(1f).graphicsLayer { translationY = height + offset() }) {
                    PrimaryTabRow(selectedTabIndex = pager.currentPage) {
                        listOf("List", "Map").forEachIndexed { index, title ->
                            Tab(
                                selected = pager.currentPage == index,
                                onClick = { scope.launch { pager.animateScrollToPage(index) } },
                                text = { Text(title) },
                            )
                        }
                    }
                    if (preview != null) TfrPreviewBanner(activityBase, now)
                    state.cachedAt?.let { TfrCacheWarning(activityBase, it) }
                }
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    // Keep horizontal gestures on Map available for panning and paging through overlaps.
                    userScrollEnabled = pager.settledPage == 0,
                ) { page ->
                    when {
                        rows == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (state.loading) CircularProgressIndicator()
                            else Text("Couldn't load TFRs. Tap Refresh to try again.")
                        }
                        page == 1 -> Box(Modifier.fillMaxSize().padding(top = inset),
                            contentAlignment = Alignment.Center) {
                            if (visible.isEmpty()) Text(emptyMessage, Modifier.padding(16.dp))
                            else TfrMap(activityBase, visible, airport, model.location, model.mapState, now) {
                                open(it, state)
                            }
                            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                        }
                        else -> PullToRefreshBox(state.loading, model::refresh, Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = scroll,
                                modifier = Modifier.fillMaxSize().nestedScroll(filterScroll),
                                contentPadding = PaddingValues(8.dp, inset + 8.dp, 8.dp, 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (visible.isEmpty()) item {
                                    Text(emptyMessage, Modifier.padding(16.dp))
                                }
                                items(visible) { row ->
                                    TfrCard(activityBase, row, now) { open(row.tfr, state) }
                                }
                            }
                        }
                    }
                }
            }
            if (showControls) {
                Surface(Modifier.onSizeChanged { filterHeight = it.height }
                    .graphicsLayer { translationY = offset() }) {
                    val zone = if (activityBase.prefShowLocalTime) ZoneId.systemDefault() else null
                    FlightTimeChips(preview, zone, layout = { TfrFilterBar(filters, chooseFilter, it) }) {
                        model.selectTime(it)
                        scroll.requestScrollToItem(0)
                    }
                }
            }
        }
    }
}
