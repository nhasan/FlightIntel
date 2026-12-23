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

package com.nadmm.airports.wx.windsaloft

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.WeatherStation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class WindsAloftState(
    val report: WindsAloftReport? = null,
    val refreshing: Boolean = false,
    val stationUnavailable: Boolean = false,
)

internal class WindsAloftViewModel(application: Application, saved: SavedStateHandle) : AndroidViewModel(application) {
    private val id = saved.get<String>(NoaaService.STATION_ID).orEmpty()
    private val mutableState = MutableStateFlow(WindsAloftState())
    val state = mutableState.asStateFlow()

    fun load(station: WeatherStation?, force: Boolean) {
        val current = state.value
        if (id.isBlank() || current.refreshing) return
        val previous = current.report?.winds
        val retry = force || (current.report != null && current.report.status != ReportStatus.AVAILABLE)
        if (!retry && previous?.isFresh(System.currentTimeMillis()) == true) return

        // Never substitute the device position or sea level for missing station data.
        val site = station?.takeIf {
            it.id == id && it.elevationFeet != null && it.latitude != null && it.latitude in -90.0..90.0 &&
                it.longitude != null && it.longitude in -180.0..180.0
        }
        mutableState.value = current.copy(refreshing = true)
        viewModelScope.launch {
            val result = WindsAloftRepository.load(getApplication(), id, site, retry, previous) { cached ->
                mutableState.value = WindsAloftState(WindsAloftReport(cached, ReportStatus.NOT_FETCHED), refreshing = true)
            }
            mutableState.value = WindsAloftState(result, stationUnavailable = site == null)
        }
    }
}
