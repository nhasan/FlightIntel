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
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class WeatherPageState(
    val results: WeatherResults? = null,
    val message: String? = null,
    val retry: Boolean = false,
    val refreshing: Boolean = false,
    val cacheOnly: Boolean = false,
)

private data class StationQuery(
    val stations: List<WeatherStation>? = null,
    val message: String? = null,
    val retry: Boolean = false,
)

/** Each page keeps its own selection and progress. Observations are shared by station ID. */
internal class WeatherPage(
    private val scope: CoroutineScope,
    private val application: Application,
    private val reports: MutableStateFlow<Map<String, StationReport>>,
    val nearby: Boolean,
) {
    private val query = MutableStateFlow(StationQuery())
    private val order = MutableStateFlow(if (nearby) WeatherOrder.DISTANCE else WeatherOrder.NAME)
    private val refreshing = MutableStateFlow(false)
    private val cacheOnly = MutableStateFlow(false)
    private var stationsJob: Job? = null
    private var reportJob: Job? = null
    private var requested: List<String> = emptyList()
    private var readStations: (() -> List<WeatherStation>?)? = null

    val state = combine(query, order, reports, refreshing, cacheOnly) { data, selection, weather, busy, savedOnly ->
        WeatherPageState(
            data.stations?.let { WeatherResults(it, weather, selection) }, data.message, data.retry, busy, savedOnly,
        )
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(5_000), WeatherPageState())

    fun select(value: WeatherOrder) {
        order.value = value
    }

    fun message(text: String) {
        stationsJob?.cancel()
        readStations = null
        query.value = StationQuery(message = text)
    }

    fun load(read: () -> List<WeatherStation>?) {
        readStations = read
        retry()
    }

    fun retry() {
        val read = readStations ?: return
        stationsJob?.cancel()
        if (query.value.retry) query.value = StationQuery()
        stationsJob = scope.launch {
            val stations = withContext(Dispatchers.IO) {
                try {
                    read()
                } catch (_: SQLiteException) {
                    null
                }
            }
            query.value = if (stations == null) {
                StationQuery(message = "Weather station data is unavailable.", retry = true)
            } else StationQuery(stations)
        }
    }

    fun loadReports(ids: List<String>, force: Boolean, savedOnly: Boolean) {
        if (ids.isEmpty()) return
        if (reportJob?.isActive == true && requested == ids && savedOnly == cacheOnly.value &&
            (!force || refreshing.value)) return
        reportJob?.cancel()
        requested = ids
        cacheOnly.value = savedOnly
        refreshing.value = force
        reportJob = scope.launch {
            try {
                val latest = MetarRepository.load(application, ids, force, savedOnly) { cached ->
                    if (cached.isNotEmpty()) reports.update { cached + it }
                }
                reports.update { it.withReports(latest) }
            } finally {
                if (reportJob == coroutineContext[Job]) refreshing.value = false
            }
        }
    }
}

/** Keep a last good in-memory report even if its file was unavailable or an older request finished late. */
internal fun Map<String, StationReport>.withReports(latest: Map<String, StationReport>) = this +
    latest.mapValues { [id, incoming] ->
        val previous = get(id)?.metar
        val next = incoming.metar
        when {
            previous == null -> incoming
            next == null || next.observationTime < previous.observationTime -> {
                val status = if (incoming.status == ReportStatus.AVAILABLE) ReportStatus.UNAVAILABLE else incoming.status
                StationReport(previous, status)
            }
            next.observationTime == previous.observationTime && next.fetchTime < previous.fetchTime ->
                incoming.copy(metar = previous)
            else -> incoming
        }
    }

internal data class WeatherNotice(val message: String, val removedId: String? = null)

internal class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    private val reports = MutableStateFlow<Map<String, StationReport>>(emptyMap())
    private val notices = Channel<WeatherNotice>(Channel.CONFLATED)
    val messages = notices.receiveAsFlow()
    val favoriteIds = db.favoriteWxIds.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val favoriteLocation = MutableStateFlow<Location?>(null)
    val nearby = WeatherPage(viewModelScope, application, reports, nearby = true)
    val favorites by lazy {
        val page = WeatherPage(viewModelScope, application, reports, nearby = false)
        viewModelScope.launch {
            combine(favoriteIds.filterNotNull(), favoriteLocation, ::Pair).collect { [ids, origin] ->
                page.load {
                    if (ids.isEmpty()) emptyList()
                    else db.getDatabase(DatabaseManager.DB_FADDS)?.favoriteWeatherStations(ids, origin)
                }
            }
        }
        page
    }

    fun locate(location: Location, radius: Int, device: Boolean) {
        val origin = Location(location)
        if (device) favoriteLocation.value = origin
        nearby.load {
            val database = db.getDatabase(DatabaseManager.DB_FADDS) ?: return@load null
            NearbyWxCursor(database, origin, radius).weatherStations()
        }
    }

    fun locationUnavailable(message: String) {
        favoriteLocation.value = null
        nearby.message(message)
    }

    fun dialUnavailable() {
        notices.trySend(WeatherNotice("No phone app available."))
    }

    fun setFavorite(id: String, favorite: Boolean) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                try {
                    if (favorite) db.addToFavoriteWx(id) else db.removeFromFavoriteWx(id)
                } catch (_: SQLiteException) {
                    false
                }
            }
            if (!success) notices.send(WeatherNotice("Couldn’t update favorites."))
            else if (!favorite) notices.send(WeatherNotice("$id removed from favorites", id))
        }
    }
}
