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

package com.nadmm.airports.afd.chart

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.afd.AirportRoute
import com.nadmm.airports.ui.map.mapOffline
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.share

@Composable
internal fun ActivityBase.AirportChartsPage(
    overview: AirportOverview?, initial: AirportRoute.Charts, back: () -> Unit,
    switch: (AirportRoute.Charts) -> Unit, retry: () -> Unit,
) {
    val compact = LocalWindowInfo.current.containerDpSize.width < 212.dp + 154.dp * LocalDensity.current.fontScale
    val title = if (compact) "Charts" else stringResource(R.string.airport_charts)
    val airport = overview?.airport?.sectionalChart()
    if (airport == null) {
        ChartUnavailable(title, overview, back, { switch(initial) }, retry)
        return
    }
    val offline = mapOffline()
    val model = viewModel {
        ChartViewModel(airport.withLayer(initial.layer, initial.zoom), createSavedStateHandle(), offline)
    }
    val feedback = rememberFeedback()
    val viewer = model.browser
    SideEffect { viewer.offline = offline }
    LifecycleResumeEffect(viewer, feedback) {
        viewer.resume(feedback)
        onPauseOrDispose { viewer.pause() }
    }
    AirportCharts(
        title, overview, viewer, window, feedback, offline, back,
        switch = { viewer.readChart { switch(AirportRoute.Charts(it.layer, it.zoom)) } },
        share = { chart ->
            val label = "${overview.toolbarSubtitle} · ${chart.layer.title}"
            feedback.share("chart link", "$label\n${chart.url}", link = chart.url)
        },
    )
}

/** Each Charts entry owns its browser until popped or replaced, even while covered by the picker. */
private class ChartViewModel(airport: AirportChart, saved: SavedStateHandle, offline: Boolean) : ViewModel() {
    val browser = ChartBrowser(airport, saved.get<Bundle>("chart"), offline)

    init {
        saved.setSavedStateProvider("chart", browser::save)
    }

    override fun onCleared() = browser.close()
}
