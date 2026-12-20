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
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.MenuProvider
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.databinding.TfrFiltersBinding
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.ui.composeView
import kotlinx.coroutines.launch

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

    private fun open(tfr: Tfr) {
        val intent = Intent(requireContext(), TfrDetailActivity::class.java)
            .putExtra(TfrListActivity.EXTRA_TFR, tfr)
        model.state.value.cachedAt?.let { intent.putExtra(TfrListActivity.EXTRA_CACHED_AT, it) }
        startActivity(intent)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun TfrScreen(state: TfrListState) {
        val pager = rememberPagerState { 2 }
        val scope = rememberCoroutineScope()
        val scroll = rememberLazyListState()
        val now by rememberTfrTime()
        LaunchedEffect(now) { model.updateTime(now) }
        val rows = state.rows
        val airport = model.airport
        var visible by remember(rows) { mutableStateOf(rows.orEmpty()) }
        val range = "within $TFR_RADIUS_NM NM"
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
        Column(Modifier.fillMaxSize().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        )) {
            PrimaryTabRow(selectedTabIndex = pager.currentPage) {
                listOf("List", "Map").forEachIndexed { index, title ->
                    Tab(
                        selected = pager.currentPage == index,
                        onClick = { scope.launch { pager.animateScrollToPage(index) } },
                        text = { Text(title) },
                    )
                }
            }
            if (airport == null && !rows.isNullOrEmpty()) key(rows) {
                AndroidView(
                    factory = {
                        val binding = TfrFiltersBinding.inflate(layoutInflater)
                        val filters = TfrFilters(binding, rows) { matches ->
                            model.mapState.reset()
                            visible = matches
                        }
                        visible = filters.matching()
                        binding.root
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            state.cachedAt?.let { TfrCacheWarning(activityBase, it) }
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
                    page == 1 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        TfrMap(activityBase, visible, airport, model.location, model.mapState, now, ::open)
                        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                    }
                    else -> PullToRefreshBox(state.loading, model::refresh, Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = scroll,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (visible.isEmpty()) item {
                                val message = when {
                                    rows.isEmpty() && state.failed -> "No matching TFRs in the saved data"
                                    airport != null -> "No TFRs $range of $airport"
                                    rows.isEmpty() -> "No TFRs found"
                                    else -> "No TFRs match the filters"
                                }
                                Text(message, Modifier.padding(16.dp))
                            }
                            items(visible) { row ->
                                TfrCard(activityBase, row, now) { open(row.tfr) }
                            }
                        }
                    }
                }
            }
        }
    }
}
