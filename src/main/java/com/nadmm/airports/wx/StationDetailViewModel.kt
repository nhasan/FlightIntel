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

package com.nadmm.airports.wx

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.wx.metar.MetarRepository
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.utils.stationDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class StationDetailState(
    val details: StationDetails? = null,
    val stationUnavailable: Boolean = false,
    val report: StationReport? = null,
    val refreshing: Boolean = false,
) {
    fun needsObservation(now: Long): Boolean {
        if (refreshing) return false
        val fetched = report?.metar?.fetchTime ?: return true
        return now - fetched >= MetarRepository.maxAge
    }
}

/** One observation, contact record and favorite per reporting station. */
internal class StationDetailViewModel(application: Application, val id: String) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    val favorite = db.favoriteWxIds.map { id in it }
    private val notices = Channel<String>(Channel.CONFLATED)
    val messages = notices.receiveAsFlow()
    private val mutableState = MutableStateFlow(StationDetailState())
    val state = mutableState.asStateFlow()

    init {
        if (id.isNotBlank()) loadStation()
    }

    suspend fun awaitStation(retry: Boolean = false): WeatherStation? {
        if (retry && state.value.stationUnavailable) loadStation()
        return state.first { it.details != null || it.stationUnavailable }.details?.station
    }

    private fun loadStation() {
        mutableState.update { it.copy(stationUnavailable = false) }
        viewModelScope.launch {
            val details = withContext(Dispatchers.IO) {
                try {
                    db.getDatabase(DatabaseManager.DB_FADDS)?.stationDetails(id)
                } catch (_: SQLiteException) {
                    null
                }
            }
            mutableState.update { it.copy(details = details, stationUnavailable = details == null) }
        }
    }

    fun setFavorite(value: Boolean) {
        viewModelScope.launch {
            if (!db.setStationFavorite(id, value)) notices.send("Couldn’t update favorites.")
        }
    }

    fun refresh() {
        if (state.value.stationUnavailable) loadStation()
        loadReport(force = true)
    }

    fun checkForUpdates() {
        if (state.value.needsObservation(System.currentTimeMillis())) loadReport(force = false)
    }

    private fun loadReport(force: Boolean) {
        if (state.value.refreshing || id.isBlank()) return
        mutableState.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            // Opening a single station has always allowed a download on mobile data.
            val latest = MetarRepository.load(getApplication(), listOf(id), force, cacheOnly = false) { cached ->
                cached[id]?.let { saved ->
                    mutableState.update { if (it.report?.metar == null) it.copy(report = saved) else it }
                }
            }.getValue(id)
            mutableState.update { it.copy(report = latest.keepingNewer(it.report?.metar), refreshing = false) }
        }
    }
}
