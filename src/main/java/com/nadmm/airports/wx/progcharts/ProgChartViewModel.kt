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

package com.nadmm.airports.wx.progcharts

import android.app.Application
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.chart.ChartState
import com.nadmm.airports.wx.chart.chartViewport
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class ProgChartState(val chart: ChartState<ImageBitmap>? = null, val loading: Boolean = true)

internal class ProgChartViewModel(application: Application, private val saved: SavedStateHandle) :
    AndroidViewModel(application) {
    private val mutableState = MutableStateFlow(ProgChartState())
    val state = mutableState.asStateFlow()
    val viewport = saved.chartViewport()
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
