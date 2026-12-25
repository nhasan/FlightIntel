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

package com.nadmm.airports.afd

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.datis.DatisRepository
import com.nadmm.airports.datis.DatisState
import com.nadmm.airports.notams.NotamRepository
import com.nadmm.airports.tfr.NearbyTfrSummary
import com.nadmm.airports.tfr.TfrFeed
import com.nadmm.airports.tfr.TfrRepository
import com.nadmm.airports.tfr.TfrSearch
import com.nadmm.airports.ui.flightTimeTicks
import com.nadmm.airports.wx.StationActions
import com.nadmm.airports.wx.metar.MetarRepository
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.withReports
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DATIS_EXPANDED = "datis_expanded"

internal enum class AirportFeed { WEATHER, NOTAMS, TFRS, DATIS }

/** Opening an airport and refreshing the whole page must leave closed D-ATIS reports alone. */
internal fun AirportOverview.requestedFeeds(datisExpanded: Boolean, only: AirportFeed? = null): List<AirportFeed> {
    val feeds = if (only == null) AirportFeed.entries else listOf(only)
    return if (datisExpanded && datis != null) feeds else feeds - AirportFeed.DATIS
}

internal data class AirportObservations(
    val reports: Map<String, StationReport> = emptyMap(),
    val cacheOnly: Boolean = false,
)

private class TfrCheck(val search: TfrSearch, val feed: TfrFeed?)

/** One airport per AirportActivity. Its runway screen shares the same in-flight observations and favorites. */
internal class AirportDetailsViewModel(
    application: Application, private val saved: SavedStateHandle,
) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    val favoriteIds = db.favoriteAirportIds
    val stationActions = StationActions(db, viewModelScope)
    private val errors = Channel<String>(Channel.CONFLATED)
    val messages = errors.receiveAsFlow()

    private val repository = NotamRepository(application)
    private val observations = MutableStateFlow(AirportObservations())
    val weather = observations.asStateFlow()
    private val datisState = MutableStateFlow(DatisState(expanded = saved[DATIS_EXPANDED] ?: false))
    val datis = datisState.asStateFlow()
    private val notices = MutableStateFlow<AirportNotams?>(null)
    private val zone = MutableStateFlow<ZoneId?>(null)
    private val restrictions = MutableStateFlow<TfrCheck?>(null)
    private val loading = mutableSetOf<AirportFeed>()
    private val manual = MutableStateFlow(false)
    val refreshing = manual.asStateFlow()
    private val page = MutableStateFlow<AirportDetailsState>(AirportDetailsState.Loading)
    val details = page.asStateFlow()

    // Re-evaluate schedules while visible. Neither the clock nor the preview touches visit history.
    val notams = combine(notices, zone, flightTimeTicks) { feed, zone, now ->
        feed?.preview(Instant.ofEpochMilli(now), zone)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    val tfrs = combine(restrictions, flightTimeTicks) { check, now ->
        check?.let { it.feed?.nearby(it.search, now) ?: NearbyTfrSummary(count = null) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun setFavorite(site: String, favorite: Boolean) {
        viewModelScope.launch {
            if (!db.setAirportFavorite(site, favorite)) errors.send("Couldn’t update favorites.")
        }
    }

    /** A restored runway can be visible before the airport fragment has a view. */
    fun restoreRunwayWeather(station: String) {
        if (page.value != AirportDetailsState.Loading || station in observations.value.reports) return
        viewModelScope.launch {
            val cached = MetarRepository.load(getApplication(), listOf(station), force = false, cacheOnly = true)
            observations.update { it.copy(reports = cached + it.reports) }
        }
    }

    /** Re-read the shared caches on return, including refreshes made in a detail screen. */
    fun start(data: AirportDetailsData?, showLocalTime: Boolean, cacheOnly: Boolean) {
        page.value = data ?: AirportDetailsState.Unavailable
        if (data == null) return
        zone.value = if (showLocalTime) data.zone ?: ZoneId.systemDefault() else null
        load(data, cacheOnly, force = false)
    }

    fun toggleDatis() {
        val data = details.value as? AirportDetailsData ?: return
        if (data.overview.datis == null) return
        val expanded = !datis.value.expanded
        saved[DATIS_EXPANDED] = expanded
        datisState.update { it.copy(expanded = expanded) }
        if (expanded) load(data, cacheOnly = false, force = false, only = AirportFeed.DATIS)
    }

    fun refresh(cacheOnly: Boolean, only: AirportFeed? = null) {
        (details.value as? AirportDetailsData)?.let { load(it, cacheOnly, force = true, only) }
    }

    private fun load(data: AirportDetailsData, cacheOnly: Boolean, force: Boolean, only: AirportFeed? = null) {
        val requested = data.overview.requestedFeeds(datis.value.expanded, only)
        // Track the entire batch before launching. A field with no stations can finish synchronously.
        val pending = requested.filterNot(loading::contains)
        if (pending.isEmpty()) return
        loading.addAll(pending)
        if (force && only != AirportFeed.DATIS) manual.value = true
        for (feed in pending) {
            viewModelScope.launch {
                try {
                    when (feed) {
                        AirportFeed.WEATHER -> loadWeather(data.weather, force, cacheOnly)
                        AirportFeed.NOTAMS -> loadNotams(data.overview.airport.faa, force)
                        AirportFeed.DATIS -> {
                            val code = data.overview.datis ?: return@launch
                            if (!datis.value.needsLoad(force)) return@launch
                            datisState.update { it.copy(loading = true) }
                            val result = DatisRepository.load(getApplication(), code, force)
                            datisState.update { it.completed(result) }
                        }
                        AirportFeed.TFRS -> {
                            val latest = TfrRepository.load(getApplication(), force)
                                ?: restrictions.value?.feed?.copy(refreshFailed = true)
                            restrictions.value = TfrCheck(TfrSearch(data.location), latest)
                        }
                    }
                } finally {
                    loading.remove(feed)
                    if (loading.isEmpty()) manual.value = false
                }
            }
        }
    }

    private suspend fun loadNotams(faa: String, force: Boolean) {
        if (faa.isBlank()) return
        val result = repository.load(faa, force)
        notices.value = withContext(Dispatchers.Default) { AirportNotams.from(result, faa, notices.value) }
    }

    private suspend fun loadWeather(weather: AirportWeather, force: Boolean, cacheOnly: Boolean) {
        if (weather.preview.isEmpty()) return
        val ids = weather.preview.map { it.id }
        val latest = MetarRepository.load(getApplication(), ids, force, cacheOnly) { cached ->
            observations.update { AirportObservations(cached + it.reports, cacheOnly) }
        }
        observations.update { AirportObservations(it.reports.withReports(latest), cacheOnly) }
    }
}
