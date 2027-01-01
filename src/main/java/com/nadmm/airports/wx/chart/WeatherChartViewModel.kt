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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.wx.ReportStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class WeatherChartViewModel(
    application: Application, private val saved: SavedStateHandle, initial: WeatherChart,
) : AndroidViewModel(application) {
    private val mutableState = MutableStateFlow(ChartState<ImageBitmap>(saved["chart"] ?: initial))
    val state = mutableState.asStateFlow()
    val viewport = saved.chartViewport()
    private var download: Job? = null

    fun load(chart: WeatherChart = state.value.chart, force: Boolean = false) {
        val current = state.value
        val same = chart == current.chart
        if (same && download?.isActive == true) return
        if (same && !force && current.status == ReportStatus.AVAILABLE && current.isFresh(System.currentTimeMillis())) return

        download?.cancel()
        if (current.chart.zoomKey != chart.zoomKey) viewport.value = ChartViewport()
        saved["chart"] = chart
        val request = current.beginLoad(chart)
        mutableState.value = request
        val retry = force || (same && !current.loading && current.status != ReportStatus.AVAILABLE)
        download = viewModelScope.launch {
            WeatherChartRepository.charts(getApplication(), request, retry).collect { mutableState.value = it }
        }
    }
}
