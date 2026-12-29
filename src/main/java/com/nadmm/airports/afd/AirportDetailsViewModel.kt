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
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.FavoriteActions
import com.nadmm.airports.data.FavoriteKind
import com.nadmm.airports.datis.DatisRepository
import com.nadmm.airports.datis.DatisState
import com.nadmm.airports.notams.NotamRepository
import com.nadmm.airports.notams.NotamResult
import com.nadmm.airports.tfr.NearbyTfrSummary
import com.nadmm.airports.tfr.TfrAirport
import com.nadmm.airports.tfr.TfrFeed
import com.nadmm.airports.tfr.TfrRepository
import com.nadmm.airports.ui.flightTimeTicks
import com.nadmm.airports.wx.metar.MetarRepository
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.withReports
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

private class TfrCheck(val airport: TfrAirport?, val feed: TfrFeed?)

/** One visit owns the catalog and in-flight feeds, including the observations shown on runways. */
internal class AirportDetailsViewModel(application: Application, site: String) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    val catalog = AirportCatalog(db, site)
    val details = AirportRecord<AirportDetailsOptions, AirportDetailsData>(viewModelScope)
    val current get() = details.state.value.data
    val favoriteIds = db.favoriteAirportIds
    val stationActions = FavoriteActions(db, viewModelScope, FavoriteKind.WEATHER)
    val airportActions = FavoriteActions(db, viewModelScope, FavoriteKind.AIRPORT, allowUndo = false)

    private val notamRepository = NotamRepository(application)
    private val observations = MutableStateFlow(AirportObservations())
    val weather = observations.asStateFlow()
    private val datisState = MutableStateFlow(DatisState())
    val datis = datisState.asStateFlow()
    private val notices = MutableStateFlow<AirportNotams?>(null)
    private val zone = MutableStateFlow<ZoneId?>(null)
    private val restrictions = MutableStateFlow<TfrCheck?>(null)
    private var tfrRequest = 0L
    private var appliedRequest = 0L
    private val loading = mutableSetOf<AirportFeed>()
    private val manual = MutableStateFlow(false)
    val refreshing = manual.asStateFlow()

    // Re-evaluate schedules while visible. Neither the clock nor the preview touches visit history.
    val notams = combine(notices, zone, flightTimeTicks) { feed, zone, now ->
        feed?.preview(Instant.ofEpochMilli(now), zone)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    val tfrs = combine(restrictions, flightTimeTicks) { check, now ->
        when {
            check == null -> null
            check.airport == null -> NearbyTfrSummary(count = null, missingPosition = true)
            else -> check.feed?.nearby(check.airport.search, now) ?: NearbyTfrSummary(count = null)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /** Android may restore a runway before the airport overview is visible. */
    fun restoreRunwayWeather(station: String) {
        if (current != null || station in observations.value.reports) return
        viewModelScope.launch {
            val cached = MetarRepository.load(getApplication(), listOf(station), force = false, cacheOnly = true)
            observations.update { it.copy(reports = cached + it.reports) }
        }
    }

    /** Re-read the shared caches on return, including refreshes made in a detail screen. */
    fun start(data: AirportDetailsData, showLocalTime: Boolean, cacheOnly: Boolean, datisExpanded: Boolean) {
        zone.value = if (showLocalTime) data.zone ?: ZoneId.systemDefault() else null
        datisState.update { it.copy(expanded = datisExpanded) }
        load(data, cacheOnly, force = false)
    }

    fun setDatisExpanded(expanded: Boolean) {
        val data = current ?: return
        if (data.overview.datis == null) return
        datisState.update { it.copy(expanded = expanded) }
        if (expanded) load(data, cacheOnly = false, force = false, only = AirportFeed.DATIS)
    }

    fun refresh(cacheOnly: Boolean, only: AirportFeed? = null) {
        current?.let { load(it, cacheOnly, force = true, only) }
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
                        AirportFeed.NOTAMS -> {
                            val faa = data.overview.airport.faa
                            if (faa.isNotBlank()) loadNotams(faa, force)
                        }
                        AirportFeed.DATIS -> {
                            val code = data.overview.datis ?: return@launch
                            if (!datis.value.needsLoad(force)) return@launch
                            datisState.update { it.copy(loading = true) }
                            val result = DatisRepository.load(getApplication(), code, force)
                            datisState.update { it.completed(result) }
                        }
                        AirportFeed.TFRS -> {
                            val origin = data.overview.airport.fixedOrigin()
                            if (origin != null) loadTfrs(TfrAirport(origin), force)
                            else restrictions.value = TfrCheck(null, null)
                        }
                    }
                } finally {
                    loading.remove(feed)
                    if (loading.isEmpty()) manual.value = false
                }
            }
        }
    }

    /** Use the whole response for the live count, independent of the list's time and filters.
     * A delayed cache hit must not undo a refresh from the other screen. */
    suspend fun loadTfrs(airport: TfrAirport, force: Boolean): TfrFeed? {
        val request = ++tfrRequest
        val incoming = TfrRepository.load(getApplication(), force)
        val previous = restrictions.value?.feed
        if (request < appliedRequest) return previous
        appliedRequest = request
        val latest = incoming?.takeIf { previous == null || it.list.fetchTime >= previous.list.fetchTime }
            ?: previous?.copy(refreshFailed = true)
        restrictions.value = TfrCheck(airport, latest)
        return latest
    }

    /** A refresh from the full list also updates Key NOTAMs. Always use the complete airport
     * response here, including when the selected navaid shares the airport's identifier. */
    suspend fun loadNotams(location: String, force: Boolean): NotamResult {
        val result = notamRepository.load(location, force)
        if (location == current?.overview?.airport?.faa) {
            withContext(Dispatchers.Default) {
                notices.update { AirportNotams.from(result, location, it) }
            }
        }
        return result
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
