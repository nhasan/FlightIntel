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

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.flightTimeTicks
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.UiUtils.showToast
import com.nadmm.airports.wx.chart.WeatherChart
import com.nadmm.airports.wx.chart.WeatherChartScreen
import com.nadmm.airports.wx.chart.WeatherChartViewModel
import com.nadmm.airports.wx.gfa.GfaForecast
import com.nadmm.airports.wx.icing.IcingForecast
import com.nadmm.airports.wx.metar.MetarScreen
import com.nadmm.airports.wx.pirep.PirepScreen
import com.nadmm.airports.wx.pirep.PirepViewModel
import com.nadmm.airports.wx.progcharts.ProgChartScreen
import com.nadmm.airports.wx.progcharts.ProgChartViewModel
import com.nadmm.airports.wx.sigmet.SigmetCategory
import com.nadmm.airports.wx.taf.TafScreen
import com.nadmm.airports.wx.taf.TafStation
import com.nadmm.airports.wx.taf.TafViewModel
import com.nadmm.airports.wx.windsaloft.WindsAloftScreen
import com.nadmm.airports.wx.windsaloft.WindsAloftViewModel
import com.nadmm.airports.wx.windsaloft.forecastHour
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal enum class WeatherTab(val label: String) {
    METAR("METAR"), TAF("TAF"), PIREP("PIREP"), WINDS_ALOFT("Winds Aloft"),
    GFA("GFA"), SIGMETS("SIGMETs"), PROG_CHARTS("Prog Charts"), ICING("Icing"),
}

class WxDetailActivity : ActivityBase() {
    private var localTime by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(NoaaService.STATION_ID).orEmpty()
        if (id.isBlank()) return finish()
        setContent { FlightIntelTheme { WeatherDetails(id) } }
    }

    override fun onResume() {
        super.onResume()
        localTime = prefShowLocalTime
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun WeatherDetails(id: String) {
        val tabs = WeatherTab.entries
        val pager = rememberPagerState { tabs.size }
        val scope = rememberCoroutineScope()
        val toolbar = TopAppBarDefaults.enterAlwaysScrollBehavior()
        Scaffold(Modifier.nestedScroll(toolbar.nestedScrollConnection), topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.weather)) },
                    navigationIcon = {
                        IconButton(onClick = ::finish) {
                            Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Back")
                        }
                    },
                    scrollBehavior = toolbar,
                )
                PrimaryScrollableTabRow(
                    selectedTabIndex = pager.currentPage, edgePadding = 8.dp, minTabWidth = 56.dp,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                ) {
                    for (tab in tabs) {
                        Tab(
                            selected = pager.currentPage == tab.ordinal,
                            onClick = { scope.launch { pager.scrollToPage(tab.ordinal) } },
                            modifier = Modifier.heightIn(min = 48.dp),
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            Text(
                                tab.label, Modifier.padding(horizontal = 10.dp),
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
                Page(id, tabs[page], pager.settledPage == page) {
                    toolbar.state.heightOffset = toolbar.state.heightOffsetLimit
                }
            }
        }
    }

    @Composable
    private fun Page(id: String, tab: WeatherTab, selected: Boolean, hideToolbar: () -> Unit) {
        when (tab) {
            WeatherTab.METAR -> {
                val station = stationModel(id)
                val observation by station.state.collectAsStateWithLifecycle()
                MetarScreen(
                    id, observation, localTime, station::refresh,
                    header = { StationHeader(station, observation, selected) },
                    copy = { copyReport("METAR", it) }, share = { shareReport("METAR", it) },
                )
            }
            WeatherTab.TAF -> {
                val model = viewModel<TafViewModel>()
                val state by model.state.collectAsStateWithLifecycle()
                OnPageVisible(selected) { model.load() }
                TafScreen(
                    state, localTime, refresh = { model.load(force = true) },
                    header = { issuer ->
                        val station = stationModel(issuer.id)
                        val observation by station.state.collectAsStateWithLifecycle()
                        StationHeader(station, observation, selected, issuer)
                    },
                    hideToolbar = hideToolbar,
                    copy = { copyReport("TAF", it) }, share = { shareReport("TAF", it) },
                )
            }
            WeatherTab.PIREP -> {
                val station = stationModel(id)
                val model = viewModel<PirepViewModel>()
                val state by model.state.collectAsStateWithLifecycle()
                val scope = rememberCoroutineScope()
                OnPageVisible(selected) { model.load(station.awaitStation(), force = false) }
                PirepScreen(
                    station.id, state, localTime,
                    refresh = { scope.launch { model.load(station.awaitStation(retry = true), force = true) } },
                    copy = ::copyReport, share = ::shareReport,
                )
            }
            WeatherTab.WINDS_ALOFT -> {
                val station = stationModel(id)
                val model = viewModel<WindsAloftViewModel>()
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
            WeatherTab.GFA -> ChartPage(GfaForecast(), selected)
            WeatherTab.SIGMETS -> ChartPage(SigmetCategory.ALL, selected)
            WeatherTab.PROG_CHARTS -> {
                val model = viewModel<ProgChartViewModel>()
                val state by model.state.collectAsStateWithLifecycle()
                OnPageVisible(selected) { model.load() }
                ProgChartScreen(state, localTime, select = { model.load(it) }, refresh = { model.load(force = true) })
            }
            WeatherTab.ICING -> ChartPage(IcingForecast(), selected)
        }
    }

    @Composable
    private fun stationModel(id: String) = viewModel<StationDetailViewModel>(key = "station:$id") {
        StationDetailViewModel(application, id)
    }

    @Composable
    private fun StationHeader(
        station: StationDetailViewModel, observation: StationDetailState, selected: Boolean, issuer: TafStation? = null,
    ) {
        val favorite by station.favorite.collectAsStateWithLifecycle(initialValue = null)
        OnPageVisible(selected) {
            station.checkForUpdates()
            station.messages.collect { showToast(this@WxDetailActivity, it) }
        }
        WxStationHeader(station.id, observation, favorite, station::setFavorite, ::dial, issuer)
    }

    @Composable
    private fun ChartPage(initial: WeatherChart, selected: Boolean) {
        // Each chart product has its own selection, image and saved state in this activity.
        val model = viewModel<WeatherChartViewModel>(key = initial.product.name) {
            WeatherChartViewModel(application, createSavedStateHandle(), initial)
        }
        val state by model.state.collectAsStateWithLifecycle()
        OnPageVisible(selected) { model.load() }
        WeatherChartScreen(state, localTime, select = { model.load(it) }, refresh = { model.load(force = true) })
    }

    // A partially swiped or prefetched page must not start downloads or follow the model hour.
    @Composable
    private fun OnPageVisible(selected: Boolean, load: suspend () -> Unit) {
        if (selected) {
            val currentLoad by rememberUpdatedState(load)
            LaunchedEffect(Unit) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { currentLoad() }
            }
        }
    }

    private fun dial(number: String) {
        try {
            startActivity(Intent(Intent.ACTION_DIAL, "tel:${DataUtils.decodePhoneNumber(number)}".toUri()))
        } catch (_: ActivityNotFoundException) {
            showToast(this, "No phone app available.")
        }
    }
}
