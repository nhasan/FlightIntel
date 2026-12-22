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

package com.nadmm.airports.wx

import android.app.Application
import android.graphics.Bitmap
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ui.FragmentColumn
import com.nadmm.airports.ui.composeView
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class ProgChartFragment : FragmentBase() {
    private val model: ProgChartViewModel by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val state by model.state.collectAsStateWithLifecycle()
        val chart = state.chart
        val refresh = { model.load(force = true) }
        if (chart != null) {
            WeatherChartScreen(chart, localTime, select = { model.load(it as ProgChart) }, refresh = refresh)
        } else {
            PullToRefreshBox(isRefreshing = false, onRefresh = refresh, modifier = Modifier.fillMaxSize()) {
                FragmentColumn {
                    if (state.loading) {
                        CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                    } else {
                        RetryMessage("Couldn’t fetch forecast times.", refresh)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        localTime = activityBase.prefShowLocalTime
        model.load()
    }
}

internal data class ProgChartState(val chart: ChartState<Bitmap>? = null, val loading: Boolean = true)

internal class ProgChartViewModel(application: Application, private val saved: SavedStateHandle) :
    AndroidViewModel(application) {
    private val mutableState = MutableStateFlow(ProgChartState())
    val state = mutableState.asStateFlow()
    private var download: Job? = null

    fun load(selection: ProgChart? = null, force: Boolean = false) {
        val current = state.value.chart
        val same = selection == null || selection == current?.chart
        if (same && download?.isActive == true) return
        if (same && !force && current?.status == ReportStatus.AVAILABLE && current.isFresh(System.currentTimeMillis())) return

        download?.cancel()
        // Save the instant so a different lead hour can be selected after a cycle change.
        if (selection != null) saved["forecast"] = selection.forecast
        val forecast = saved.get<Long>("forecast")
        val request = current?.beginLoad(selection ?: current.chart)
        mutableState.value = ProgChartState(request)
        val retry = force || (same && current != null && !current.loading && current.status != ReportStatus.AVAILABLE)
        download = viewModelScope.launch {
            ProgChartRepository.charts(getApplication(), request, forecast, retry).collect { result ->
                if (result != null && !result.loading) saved["forecast"] = (result.chart as ProgChart).forecast
                mutableState.value = ProgChartState(result, result?.loading == true)
            }
        }
    }
}
