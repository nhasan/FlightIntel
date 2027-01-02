/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.ui.FavoriteFeedback
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.ToolbarNavigationIcon
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.copy
import com.nadmm.airports.ui.dial
import com.nadmm.airports.ui.flightTimeTicks
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.share
import com.nadmm.airports.wx.chart.WeatherCharts
import com.nadmm.airports.wx.metar.MetarHistoryScreen
import com.nadmm.airports.wx.metar.MetarHistoryViewModel
import com.nadmm.airports.wx.metar.MetarModeHeader
import com.nadmm.airports.wx.metar.MetarScreen
import com.nadmm.airports.wx.pirep.PirepScreen
import com.nadmm.airports.wx.pirep.PirepViewModel
import com.nadmm.airports.wx.taf.TafScreen
import com.nadmm.airports.wx.taf.TafStation
import com.nadmm.airports.wx.taf.TafViewModel
import com.nadmm.airports.wx.windsaloft.WindsAloftScreen
import com.nadmm.airports.wx.windsaloft.WindsAloftViewModel
import com.nadmm.airports.wx.windsaloft.forecastHour
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityBase.WeatherDetailsScreen(
    station: WeatherRoute.Station, session: WeatherSession, charts: WeatherCharts, localTime: Boolean,
    back: () -> Unit, airport: WeatherAirport? = null, switch: (WeatherTab) -> Unit,
) {
    val tabs = WeatherTab.entries
    val pager = rememberPagerState(initialPage = station.initialTab.ordinal) { tabs.size }
    // Keep offscreen report positions and selections when another tab is visible during rotation.
    val reports = rememberSaveableStateHolder()
    val tab = tabs[pager.settledPage]
    val scope = rememberCoroutineScope()
    val toolbar = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val feedback = rememberFeedback()
    Scaffold(Modifier.nestedScroll(toolbar.nestedScrollConnection), snackbarHost = { FeedbackHost(feedback) }, topBar = {
        Column {
            TopAppBar(
                title = { WeatherTitle(station.id.takeIf { tab.stationReport }) },
                actions = {
                    if (tab.stationReport) {
                        TooltipIconButton(
                            R.drawable.ic_outline_search_24, "Switch weather station",
                            enabled = !pager.isScrollInProgress,
                        ) { switch(tab) }
                    }
                },
                navigationIcon = {
                    ToolbarNavigationIcon(onClick = back)
                },
                scrollBehavior = toolbar,
            )
            PrimaryScrollableTabRow(
                selectedTabIndex = pager.currentPage, edgePadding = 8.dp, minTabWidth = 56.dp,
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            ) {
                for (item in tabs) {
                    Tab(
                        selected = pager.currentPage == item.ordinal,
                        onClick = { scope.launch { pager.scrollToPage(item.ordinal) } },
                        modifier = Modifier.heightIn(min = 48.dp),
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Text(
                            item.label, Modifier.padding(horizontal = 10.dp),
                            style = MaterialTheme.typography.titleSmall, maxLines = 1,
                        )
                    }
                }
            }
        }
    }) { padding ->
        HorizontalPager(
            state = pager, key = { tabs[it].name },
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
        ) { page ->
            val product = tabs[page]
            val selected = pager.settledPage == page
            if (product.stationReport) {
                reports.SaveableStateProvider(product.name) {
                    StationReportPage(station.id, product, session, localTime, selected, feedback, airport) {
                        toolbar.state.heightOffset = toolbar.state.heightOffsetLimit
                    }
                }
            } else charts.Page(product, localTime, selected)
        }
    }
}

@Composable
private fun WeatherTitle(id: String?) {
    val weather = stringResource(R.string.weather)
    if (id == null) Text(weather)
    else BoxWithConstraints {
        // Preserve the station identifier even at the largest text sizes.
        val compact = maxWidth < 172.dp * LocalDensity.current.fontScale
        Text(if (compact) id else "$weather · $id", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ActivityBase.StationReportPage(
    id: String, tab: WeatherTab, session: WeatherSession, localTime: Boolean, selected: Boolean,
    feedback: Feedback, airport: WeatherAirport?, hideToolbar: () -> Unit,
) {
    when (tab) {
        WeatherTab.METAR -> {
            val station = stationModel(id, session)
            val observation by station.state.collectAsStateWithLifecycle()
            var history by rememberSaveable(id) { mutableStateOf(false) }
            val header: @Composable () -> Unit = {
                MetarModeHeader(history, onSelect = { history = it }) {
                    StationHeader(station, observation, selected, feedback, airport = airport, showCurrent = !history)
                }
            }
            val copy: (String) -> Unit = { feedback.copy("METAR", it) }
            val share: (String) -> Unit = { feedback.share("METAR", it) }
            rememberSaveableStateHolder().SaveableStateProvider(history) {
                if (history) {
                    val model = viewModel(key = "history:$id") { MetarHistoryViewModel(application, id) }
                    val state by model.state.collectAsStateWithLifecycle()
                    OnPageVisible(selected) { model.load() }
                    MetarHistoryScreen(
                        id, state, observation.details, localTime, refresh = { model.load(force = true) },
                        header = header, copy = copy, share = share,
                    )
                } else {
                    MetarScreen(id, observation, localTime, station::refresh, header, copy, share)
                }
            }
        }
        WeatherTab.TAF -> {
            val model = viewModel { TafViewModel(application, id) }
            val state by model.state.collectAsStateWithLifecycle()
            OnPageVisible(selected) { model.load() }
            TafScreen(
                state, localTime, refresh = { model.load(force = true) },
                header = { issuer ->
                    val station = stationModel(issuer.id, session)
                    val observation by station.state.collectAsStateWithLifecycle()
                    StationHeader(station, observation, selected, feedback, issuer)
                },
                hideToolbar = hideToolbar,
                copy = { feedback.copy("TAF", it) }, share = { feedback.share("TAF", it) },
            )
        }
        WeatherTab.PIREP -> {
            val station = stationModel(id, session)
            val model = viewModel { PirepViewModel(application, id) }
            val state by model.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            OnPageVisible(selected) { model.load(station.awaitStation(), force = false) }
            PirepScreen(
                station.id, state, localTime,
                refresh = { scope.launch { model.load(station.awaitStation(retry = true), force = true) } },
                copy = feedback::copy, share = feedback::share,
            )
        }
        WeatherTab.WINDS_ALOFT -> {
            val station = stationModel(id, session)
            val model = viewModel { WindsAloftViewModel(application, id) }
            val state by model.state.collectAsStateWithLifecycle()
            val site by station.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            var hour by remember { mutableLongStateOf(forecastHour(System.currentTimeMillis())) }
            OnPageVisible(selected) {
                flightTimeTicks.map(::forecastHour).distinctUntilChanged().collect {
                    hour = it
                    model.load(station.awaitStation(), force = false)
                }
            }
            WindsAloftScreen(station.id, site.details?.station, state, hour, localTime) {
                scope.launch { model.load(station.awaitStation(retry = true), force = true) }
            }
        }
        else -> error("Expected a station report")
    }
}

@Composable
private fun ActivityBase.stationModel(id: String, session: WeatherSession) =
    viewModel(key = "station:$id") { StationDetailViewModel(application, id, session) }

@Composable
private fun StationHeader(
    station: StationDetailViewModel, observation: StationDetailState, selected: Boolean,
    feedback: Feedback, issuer: TafStation? = null, airport: WeatherAirport? = null, showCurrent: Boolean = true,
) {
    val favorite by station.favorite.collectAsStateWithLifecycle(initialValue = null)
    OnPageVisible(selected && showCurrent) { station.checkForUpdates() }
    if (selected) FavoriteFeedback(station.actions, feedback)
    val position = remember(airport, observation.details) {
        airport?.let { observation.details?.station?.fromAirport(it) }
    }
    WxStationHeader(station.id, observation, favorite, station::setFavorite, feedback::dial, issuer, position, showCurrent)
}

// A partially swiped or prefetched page must not start downloads or follow the model hour.
@Composable
internal fun OnPageVisible(selected: Boolean, load: suspend () -> Unit) {
    if (selected) {
        val currentLoad by rememberUpdatedState(load)
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { currentLoad() }
        }
    }
}
