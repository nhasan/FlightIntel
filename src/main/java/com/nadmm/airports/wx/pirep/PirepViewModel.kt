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

package com.nadmm.airports.wx.pirep

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.WeatherStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class PirepState(
    val reports: Pirep? = null,
    val items: List<PirepDetails> = emptyList(),
    val status: ReportStatus = ReportStatus.NOT_FETCHED,
    val refreshing: Boolean = false,
) {
    // A retry hides the previous warning, but the failed request still ended the initial load.
    val initialLoad get() = reports == null && status.failure == null
    val warning get() = status.failure.takeUnless { refreshing }

    val count: String = buildString {
        append(items.size).append(if (items.size == 1) " report" else " reports")
        val urgent = items.count { it.urgent }
        if (urgent > 0) append(" · $urgent urgent")
    }
}

internal class PirepViewModel(application: Application, private val id: String) : AndroidViewModel(application) {
    private val mutableState = MutableStateFlow(PirepState())
    val state = mutableState.asStateFlow()

    fun load(station: WeatherStation?, force: Boolean) {
        val current = state.value
        if (id.isBlank() || current.refreshing) return
        val retry = force || current.status.failure != null
        if (!retry && current.reports?.isFresh(System.currentTimeMillis()) == true) return
        mutableState.value = current.copy(refreshing = true)
        viewModelScope.launch(Dispatchers.Default) {
            val result = PirepRepository.load(getApplication(), id, retry, current.reports) { cached ->
                if (current.reports !== cached) {
                    mutableState.value = PirepState(cached, cached.prepare(station), refreshing = true)
                }
            }
            val reports = result.reports
            val items = if (mutableState.value.reports === reports) mutableState.value.items
                else reports?.prepare(station).orEmpty()
            mutableState.value = PirepState(reports, items, result.status)
        }
    }

    private fun Pirep.prepare(station: WeatherStation?): List<PirepDetails> {
        val measured = FloatArray(2)
        return details(station?.declination ?: 0f) { latitude, longitude ->
            if (station?.latitude == null || station.longitude == null) return@details null
            Location.distanceBetween(station.latitude, station.longitude, latitude, longitude, measured)
            PirepPosition(measured[0], measured[1])
        }
    }
}
