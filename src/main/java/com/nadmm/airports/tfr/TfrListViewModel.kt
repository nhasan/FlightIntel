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
package com.nadmm.airports.tfr

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class TfrRow(val tfr: Tfr, val nearby: NearbyTfr? = null) {
    val shapes: List<TfrShape> get() = nearby?.shapes ?: tfr.shapes
}

internal data class TfrListState(
    val rows: List<TfrRow>? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
)

internal class TfrListViewModel(application: Application, saved: SavedStateHandle) :
    AndroidViewModel(application) {
    val airport = saved.get<String>(TfrListActivity.AIRPORT)
    val location = saved.get<Location>(TfrListActivity.LOCATION)
    val mapState = TfrMapState()
    private val search = location?.let(::TfrSearch)
    private val current = MutableStateFlow(TfrListState())
    val state = current.asStateFlow()

    init {
        load(force = false)
    }

    fun refresh() = load(force = true)

    private fun load(force: Boolean) {
        if (current.value.loading) return
        current.value = current.value.copy(loading = true, failed = false)
        viewModelScope.launch {
            val rows = if (search == null) {
                nationwide(force)
            } else {
                TfrRepository.nearby(getApplication(), search, force)?.map { TfrRow(it.tfr, it) }
            }
            if (rows != null) mapState.pick = null
            current.value = TfrListState(rows ?: current.value.rows, failed = rows == null)
        }
    }

    private suspend fun nationwide(force: Boolean): List<TfrRow>? = coroutineScope {
        val fix = async { deviceLocation(getApplication()) }
        val entries = TfrRepository.load(getApplication(), force)?.entries
        if (entries.isNullOrEmpty()) {
            fix.cancel()
            return@coroutineScope entries?.let { emptyList() }
        }
        val device = fix.await()?.let(::TfrSearch)
        withContext(Dispatchers.Default) { TfrSearch.nationwide(entries, device) }
    }
}
