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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class TfrRow(val tfr: Tfr, val nearby: NearbyTfr? = null) {
    val shapes: List<TfrShape> get() = nearby?.shapes ?: tfr.shapes
    val airportShapes get() = nearby?.takeIf { it.origin == TfrOrigin.AIRPORT }?.shapes
    val schedules by lazy { tfr.schedules(airportShapes ?: tfr.timedAreas) }

    fun timingAt(now: Long) = schedules.timingAt(now)
}

/** A minute tick reuses the downloaded notices and the original search location.
 * A partial expiry can change the nearest footprint, bearing and list order. */
internal class TfrResults(
    private val entries: List<Tfr>,
    private val airport: TfrSearch? = null,
    private val device: TfrSearch? = null,
) {
    fun rowsAt(now: Long): List<TfrRow> =
        if (airport != null) airport.nearby(entries, now).map { TfrRow(it.tfr, it) }
        else TfrSearch.nationwide(entries, device, now)
}

internal data class TfrListState(
    val rows: List<TfrRow>? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val updatedAt: Long? = null,
) {
    val cachedAt: Long? get() = updatedAt?.takeIf { failed }
}

internal class TfrListViewModel(application: Application, saved: SavedStateHandle) :
    AndroidViewModel(application) {
    val airport = saved.get<String>(TfrListActivity.AIRPORT)
    val location = saved.get<Location>(TfrListActivity.LOCATION)
    val mapState = TfrMapState()
    private val search = location?.let(::TfrSearch)
    private val current = MutableStateFlow(TfrListState())
    private var results: TfrResults? = null
    val state = current.asStateFlow()

    init {
        load(force = false)
    }

    fun refresh() = load(force = true)

    suspend fun updateTime(now: Long) {
        val snapshot = results ?: return
        val previous = current.value
        if (previous.loading) return
        val rows = withContext(Dispatchers.Default) { snapshot.rowsAt(now) }
        current.compareAndSet(previous, previous.copy(rows = rows))
    }

    private fun load(force: Boolean) {
        if (current.value.loading) return
        val previous = current.value
        // Keep the warning visible while retrying a saved feed.
        current.value = previous.copy(loading = true, failed = previous.cachedAt != null)
        viewModelScope.launch {
            val fix = if (search == null) async { deviceLocation(getApplication()) } else null
            val feed = TfrRepository.load(getApplication(), force)
            // Keep the current fix, filters and map selection if we already show this copy.
            if (feed == null || feed.refreshFailed && previous.updatedAt == feed.list.fetchTime) {
                fix?.cancel()
                current.value = previous.copy(failed = true)
                return@launch
            }
            val entries = feed.list.entries
            val device = if (entries.isEmpty()) {
                fix?.cancel()
                null
            } else fix?.await()?.let(::TfrSearch)
            val snapshot = TfrResults(entries, airport = search, device = device)
            val rows = withContext(Dispatchers.Default) { snapshot.rowsAt(System.currentTimeMillis()) }
            results = snapshot
            mapState.pick = null
            current.value = TfrListState(rows, failed = feed.refreshFailed, updatedAt = feed.list.fetchTime)
        }
    }
}
