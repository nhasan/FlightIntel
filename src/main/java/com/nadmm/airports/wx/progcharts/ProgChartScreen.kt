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

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.FlightIntelPullToRefreshBox
import com.nadmm.airports.ui.ScreenColumn
import com.nadmm.airports.ui.rememberInitialLoad
import com.nadmm.airports.wx.RetryMessage
import com.nadmm.airports.wx.chart.ChartViewport
import com.nadmm.airports.wx.chart.WeatherChartScreen

@Composable
internal fun ProgChartScreen(
    state: ProgChartState, viewport: MutableState<ChartViewport>, localTime: Boolean, selected: Boolean,
    select: (ProgChart) -> Unit, refresh: () -> Unit,
) {
    val chart = state.chart
    if (chart != null) {
        WeatherChartScreen(
            chart, viewport, localTime, selected, select = { select(it as ProgChart) }, refresh = refresh,
        )
    } else {
        val scroll = rememberScrollState()
        val initial = rememberInitialLoad(state.loading)
        FlightIntelPullToRefreshBox(scroll, state.loading, refresh, enabled = selected, hasContent = !initial) {
            ScreenColumn(scrollState = scroll) {
                when {
                    initial -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                    state.loading -> Text("Loading forecast times…")
                    else -> RetryMessage("Couldn’t fetch forecast times.", refresh)
                }
            }
        }
    }
}
