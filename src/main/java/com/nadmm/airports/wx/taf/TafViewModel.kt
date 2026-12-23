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

package com.nadmm.airports.wx.taf

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.ReportStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class TafState(
    val station: TafStation? = null,
    val report: TafReport? = null,
    val refreshing: Boolean = false,
    val stationError: String? = null,
)

internal class TafViewModel(application: Application, saved: SavedStateHandle) : AndroidViewModel(application) {
    val id = saved.get<String>(NoaaService.STATION_ID).orEmpty()
    private val db = DatabaseManager.instance(application)
    private val mutableState = MutableStateFlow(TafState())
    val state = mutableState.asStateFlow()

    // The pager may compose this tab before the pilot opens it. Fetch only when it is shown.
    fun load(force: Boolean = false) {
        val current = state.value
        if (current.refreshing || id.isBlank()) return
        val previous = current.report?.taf
        if (!force && previous != null && !current.report.saved && previous.isFresh(System.currentTimeMillis())) return

        mutableState.update { it.copy(refreshing = true, stationError = null) }
        viewModelScope.launch {
            val station = current.station ?: try {
                withContext(Dispatchers.IO) {
                    val database = db.getDatabase(DatabaseManager.DB_FADDS)
                        ?: throw SQLiteException("Station database unavailable")
                    database.tafStation(id)
                }
            } catch (_: SQLiteException) {
                mutableState.value = TafState(stationError = "Station information unavailable.")
                return@launch
            }
            if (station == null) {
                mutableState.value = TafState(stationError = "No station issues a TAF within $TAF_RADIUS_NM NM of $id.")
                return@launch
            }
            mutableState.update { it.copy(station = station) }
            val report = TafRepository.load(getApplication(), station.id, force, previous) { cached ->
                mutableState.update { it.copy(report = TafReport(cached, ReportStatus.NOT_FETCHED)) }
            }
            mutableState.value = TafState(station, report)
        }
    }
}
