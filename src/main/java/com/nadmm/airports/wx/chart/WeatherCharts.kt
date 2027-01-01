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

package com.nadmm.airports.wx.chart

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.ViewModelStoreProvider
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.wx.OnPageVisible
import com.nadmm.airports.wx.WeatherTab
import com.nadmm.airports.wx.gfa.GfaForecast
import com.nadmm.airports.wx.icing.IcingForecast
import com.nadmm.airports.wx.progcharts.ProgChartScreen
import com.nadmm.airports.wx.progcharts.ProgChartViewModel
import com.nadmm.airports.wx.sigmet.SigmetCategory

/** Share charts across station changes, releasing images when the user leaves details. */
@Composable
internal fun ActivityBase.rememberWeatherCharts(): WeatherCharts {
    val stores = rememberViewModelStoreProvider()
    val pages = rememberSaveableStateHolder()
    return remember(stores, pages) { WeatherCharts(application, stores, pages) }
}

internal class WeatherCharts(
    private val application: Application,
    private val stores: ViewModelStoreProvider,
    private val pages: SaveableStateHolder,
) {
    @Composable
    fun Page(tab: WeatherTab, localTime: Boolean, selected: Boolean) {
        pages.SaveableStateProvider(tab.name) {
            // The saved-state registry must belong to this tab, even while another station is open.
            val owner = rememberViewModelStoreOwner(tab.name, stores)
            when (tab) {
                WeatherTab.GFA -> ChartPage(owner, GfaForecast(), localTime, selected)
                WeatherTab.SIGMETS -> ChartPage(owner, SigmetCategory.ALL, localTime, selected)
                WeatherTab.PROG_CHARTS -> {
                    val model = viewModel<ProgChartViewModel>(owner)
                    val state by model.state.collectAsStateWithLifecycle()
                    OnPageVisible(selected) { model.load() }
                    ProgChartScreen(
                        state, model.viewport, localTime, selected,
                        select = { model.load(it) }, refresh = { model.load(force = true) },
                    )
                }
                WeatherTab.ICING -> ChartPage(owner, IcingForecast(), localTime, selected)
                else -> error("Expected a chart")
            }
        }
    }

    @Composable
    private fun ChartPage(
        owner: ViewModelStoreOwner, initial: WeatherChart, localTime: Boolean, selected: Boolean,
    ) {
        val model = viewModel(owner) {
            WeatherChartViewModel(application, createSavedStateHandle(), initial)
        }
        val state by model.state.collectAsStateWithLifecycle()
        OnPageVisible(selected) { model.load() }
        WeatherChartScreen(
            state, model.viewport, localTime, selected,
            select = { model.load(it) }, refresh = { model.load(force = true) },
        )
    }
}
