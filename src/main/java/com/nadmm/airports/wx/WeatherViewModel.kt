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
import com.nadmm.airports.data.FavoriteActions
import com.nadmm.airports.data.FavoriteKind
import com.nadmm.airports.permissions.NearbyQuery
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapOrigin
import com.nadmm.airports.wx.metar.MetarRepository
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.utils.NearbyWxCursor
import com.nadmm.airports.wx.utils.favoriteWeatherStations
import com.nadmm.airports.wx.utils.weatherStations
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class WeatherPageState(
    val results: WeatherResults? = null,
    val origin: MapOrigin? = null,
    val message: String? = null,
    val retry: Boolean = false,
    val refreshing: Boolean = false,
    val cacheOnly: Boolean = false,
)

internal data class StationQuery(
    val stations: List<WeatherStation>? = null,
    val origin: MapOrigin? = null,
    val message: String? = null,
    val retry: Boolean = false,
    val pending: Boolean = false,
) {
    val reportIds get() = stations?.mapTo(mutableSetOf(), WeatherStation::id).orEmpty()
}

/** A pending query may still display old rows. Movement can reorder the same set of stations. */
internal fun Flow<StationQuery>.reportRequests() = filterNot { it.pending }
    .map { it.reportIds }
    .distinctUntilChanged()
    .filterNot { it.isEmpty() }

/** Nearby and Favorites each own the state shared by their List and Map tabs. */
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
    private var requested: Set<String> = emptySet()
    private var readStations: (() -> StationQuery)? = null
    val map = FacilityMapState()

    val state = combine(query, order, reports, refreshing, cacheOnly) { data, selection, weather, busy, savedOnly ->
        WeatherPageState(
            results = data.stations?.let { WeatherResults(it, weather, selection) },
            origin = data.origin, message = data.message, retry = data.retry, refreshing = busy, cacheOnly = savedOnly,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        // A hidden page may have lost its position while it had no subscribers.
        scope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), WeatherPageState(),
    )

    fun select(value: WeatherOrder) {
        order.value = value
    }

    fun reset() {
        stationsJob?.cancel()
        reportJob?.cancel()
        readStations = null
        stationsJob = null
        requested = emptySet()
        refreshing.value = false
        query.value = StationQuery()
        map.recenter()
    }

    fun load(origin: MapOrigin? = null, read: () -> List<WeatherStation>?) {
        // Publish the radius and center with the corresponding stations, even during a location change.
        readStations = { StationQuery(read(), origin) }
        retry()
    }

    fun retry() {
        val read = readStations ?: return
        stationsJob?.cancel()
        query.update { if (it.retry) StationQuery(pending = true) else it.copy(pending = true) }
        stationsJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    read()
                } catch (_: SQLiteException) {
                    null
                }
            }
            query.value = if (result?.stations == null) {
                StationQuery(message = "Weather station data is unavailable.", retry = true)
            } else result
        }
    }

    fun refresh(savedOnly: Boolean) {
        val current = query.value
        if (current.retry) retry()
        else loadReports(current.reportIds, force = true, savedOnly)
    }

    suspend fun observeReports(savedOnly: () -> Boolean) {
        query.reportRequests().collect { ids -> loadReports(ids, force = false, savedOnly()) }
    }

    private fun loadReports(ids: Set<String>, force: Boolean, savedOnly: Boolean) {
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
        val previous = get(id)
        val report = incoming.keepingNewer(previous?.metar)
        // A failed pull can leave a file younger than 30 minutes. Keep its saved label on return
        // until a subsequent download confirms the observation, including for runway winds.
        if (previous?.saved == true && report.status == ReportStatus.AVAILABLE &&
            report.metar?.fetchTime == previous.metar?.fetchTime &&
            report.metar?.observationTime == previous.metar?.observationTime
        ) previous else report
    }

internal class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    private val reports = MutableStateFlow<Map<String, StationReport>>(emptyMap())
    val actions = FavoriteActions(db, viewModelScope, FavoriteKind.WEATHER)
    private val favoriteLocation = MutableStateFlow<Location?>(null)
    private val deviceQuery = NearbyQuery(distanceMeters = Location::distanceTo)
    private var fixedOrigin: WeatherOrigin.Fixed? = null
    val nearby = WeatherPage(viewModelScope, application, reports, nearby = true)
    val favorites by lazy {
        val page = WeatherPage(viewModelScope, application, reports, nearby = false)
        viewModelScope.launch {
            combine(actions.favoriteIds.filterNotNull(), favoriteLocation, ::Pair).collect { [ids, origin] ->
                page.load {
                    if (ids.isEmpty()) emptyList()
                    else db.getDatabase(DatabaseManager.DB_FADDS)?.favoriteWeatherStations(ids, origin)
                }
            }
        }
        page
    }

    fun locate(location: Location, radius: Int) {
        if (!deviceQuery.update(location, radius)) return
        val origin = Location(location)
        favoriteLocation.value = origin
        loadNearby(origin, MapOrigin(origin.latitude, origin.longitude, radius), searchOriginId = null)
    }

    fun loadFixed(origin: WeatherOrigin.Fixed) {
        if (fixedOrigin == origin) return
        fixedOrigin = origin
        val location = Location("").apply {
            latitude = origin.area.latitude
            longitude = origin.area.longitude
            altitude = origin.altitude
        }
        loadNearby(location, origin.area, searchOriginId = origin.id.takeIf { origin.isStation })
    }

    private fun loadNearby(origin: Location, area: MapOrigin, searchOriginId: String?) {
        nearby.load(area) {
            val database = db.getDatabase(DatabaseManager.DB_FADDS) ?: return@load null
            NearbyWxCursor(database, origin, area.radiusNm, includeUnlistedSensors = searchOriginId != null)
                .weatherStations(searchOriginId = searchOriginId)
        }
    }

    fun locationUnavailable() {
        deviceQuery.clear()
        favoriteLocation.value = null
        nearby.reset()
    }
}
