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
import android.database.sqlite.SQLiteException
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.FavoriteActions
import com.nadmm.airports.data.FavoriteKind
import com.nadmm.airports.data.RecentSearches
import com.nadmm.airports.data.searchTerm
import com.nadmm.airports.permissions.NearbyQuery
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapOrigin
import com.nadmm.airports.ui.map.facilityMapSaver
import com.nadmm.airports.utils.DbUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class AirportPageState(
    val results: AirportResults? = null,
    val message: String? = null,
    val request: AirportSearch? = null,
    val origin: MapOrigin? = null,
)

/** Exclude only the reference site. Other facilities can share its coordinates or identifier. */
internal data class AirportArea(val origin: MapOrigin, val excludeSite: String? = null) {
    fun includes(airport: AirportListDataModel) = airport.siteNumber != excludeSite &&
        airport.distance != null && airport.distance <= origin.radiusNm
}

internal enum class AirportSource(val initialOrder: AirportOrder) {
    NEARBY(AirportOrder.DISTANCE), FAVORITES(AirportOrder.NAME), SEARCH(AirportOrder.RELEVANCE),
}

/** Each source owns its controls, map selection and camera across List and Map. */
internal class AirportPage(
    private val scope: CoroutineScope,
    private val source: AirportSource,
    private val saved: SavedStateHandle,
) {
    private data class Data(
        val request: AirportSearch? = null,
        val rows: List<AirportListDataModel>? = null,
        val message: String? = null,
        val origin: MapOrigin? = null,
    )

    @OptIn(SavedStateHandleSaveableApi::class)
    val map = saved.saveable("$source.map", saver = facilityMapSaver) { FacilityMapState() }
    val orders = AirportOrder.entries.filter {
        when (it) {
            AirportOrder.DISTANCE, AirportOrder.RELEVANCE -> it == source.initialOrder
            else -> true
        }
    }
    private val initial = AirportOptions(source.initialOrder)
    private val options = saved.getMutableStateFlow("$source.options", initial)
    private val data = MutableStateFlow(Data())
    private var job: Job? = null
    private var requestedArea: AirportArea? = null
    private var loadedRevision = 0L
    private var retryLoad: (() -> Unit)? = null

    val state = combine(data, options) { loaded, selection ->
        AirportPageState(
            loaded.rows?.let { AirportResults(it, selection) }, loaded.message, loaded.request, loaded.origin,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        // A hidden page may have lost its position while it had no subscribers.
        scope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), AirportPageState(),
    )

    // List results are calculated in the background. Consecutive taps must use the latest selection.
    fun toggle(filter: AirportFilter) = options.update { it.toggle(filter) }

    fun clearFilters() = options.update { it.copy(filters = emptySet()) }

    fun sort(order: AirportOrder): Boolean {
        if (order == options.value.order) return false
        options.update { it.copy(order = order) }
        return true
    }

    fun reset() {
        job?.cancel()
        requestedArea = null
        retryLoad = null
        data.value = Data()
        if (source == AirportSource.SEARCH) {
            saved.remove<String>("submitted")
            options.value = initial
        }
        map.recenter()
    }

    fun retry() {
        retryLoad?.invoke()
    }

    fun load(
        request: AirportSearch? = null, area: AirportArea? = null, revision: Long = 0L,
        read: () -> List<AirportListDataModel>?,
    ) {
        // Reuse a completed or in-flight query on return. Favorites can change without a change of area.
        if (data.value.message == null && loadedRevision == revision) {
            if (request != null && request == data.value.request) return
            if (area != null && area == requestedArea) return
        }
        job?.cancel()
        loadedRevision = revision
        requestedArea = area
        retryLoad = null
        if (request != null) {
            // A restored full search has no rows yet. Only a different search clears its controls.
            val term = request.term.takeIf { request.submitted }
            if (saved.get<String>("submitted") != term) options.value = initial
            saved["submitted"] = term
        }
        if (request != data.value.request || data.value.rows == null) data.value = Data(request, origin = area?.origin)
        job = scope.launch {
            val airports = withContext(Dispatchers.IO) {
                try {
                    read()
                } catch (_: SQLiteException) {
                    null
                }
            }
            data.value = if (airports == null) {
                retryLoad = { load(request, area, revision, read) }
                Data(request, message = "Airport data is unavailable.", origin = area?.origin)
            } else Data(request, airports, origin = area?.origin)
        }
    }
}

internal class AirportsViewModel(application: Application, saved: SavedStateHandle) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    val history by lazy { RecentSearches(application, RecentSearches.Source.AIRPORTS) }
    val actions = FavoriteActions(db, viewModelScope, FavoriteKind.AIRPORT)
    val favoriteIds get() = actions.favoriteIds

    val nearby by lazy { AirportPage(viewModelScope, AirportSource.NEARBY, saved) }
    val search by lazy { AirportPage(viewModelScope, AirportSource.SEARCH, saved) }
    private val deviceQuery = NearbyQuery(distanceMeters = Location::distanceTo)
    private val deviceRevision = MutableStateFlow(db.airportRevision)
    private val favoriteLocation = MutableStateFlow<Location?>(null)
    val favorites by lazy {
        val page = AirportPage(viewModelScope, AirportSource.FAVORITES, saved)
        viewModelScope.launch {
            combine(favoriteIds.filterNotNull(), favoriteLocation, deviceRevision) { sites, location, _ -> sites to location }
                .collect { [sites, location] -> page.load { favoriteRows(sites, location) } }
        }
        page
    }

    /** Refresh Favorites even without location. Wait for a fresh or revalidated fix for Nearby. */
    fun resumeDevice() {
        val revision = db.airportRevision
        if (deviceRevision.value == revision) return
        deviceQuery.clear()
        deviceRevision.value = revision
    }

    fun locate(position: Location, radius: Int) {
        if (!deviceQuery.update(position, radius)) return
        val location = Location(position)
        favoriteLocation.value = location
        loadNearby(location, radius, excludeSite = null)
    }

    fun locationUnavailable() {
        deviceQuery.clear()
        favoriteLocation.value = null
        nearby.reset()
    }

    fun loadFixed(origin: AirportListOrigin.Fixed, radius: Int) {
        loadNearby(origin.location(), radius, origin.siteNumber)
    }

    private fun favoriteRows(sites: Set<String>, location: Location?): List<AirportListDataModel>? {
        if (sites.isEmpty()) return emptyList()
        val database = db.getDatabase(DatabaseManager.DB_FADDS) ?: return null
        val origin = location?.let(::AirportOrigin)
        return sites.chunked(900).flatMap { ids ->
            val selection = "a.${Airports.SITE_NUMBER} IN (${ids.joinToString { "?" }})"
            AirportsCursorHelper.query(database, selection, ids.toTypedArray()).airportRows(origin)
        }.withCardDetails(database, includeMapData = true)
    }

    private fun loadNearby(location: Location, radius: Int, excludeSite: String?) {
        val area = AirportArea(MapOrigin(location.latitude, location.longitude, radius), excludeSite)
        nearby.load(area = area, revision = db.airportRevision) {
            val database = db.getDatabase(DatabaseManager.DB_FADDS) ?: return@load null
            // As for nearby Navaids, allow for ellipsoidal distances at the edge of the spherical box.
            val box = DbUtils.getBoundingBoxSelection(
                Airports.REF_LATTITUDE_DEGREES, Airports.REF_LONGITUDE_DEGREES, location, radius + 1,
            )
            AirportsCursorHelper.query(database, box.first, box.second).airportRows(AirportOrigin(location))
                .filter(area::includes)
                .withCardDetails(database, includeMapData = true)
        }
    }

    fun searchFor(text: String?, submitted: Boolean) {
        val term = text?.searchTerm()
        if (term == null) {
            search.reset()
            return
        }
        val request = AirportSearch(term, submitted)
        search.load(request, revision = db.airportRevision) { db.getDatabase(DatabaseManager.DB_FADDS)?.let(request::find) }
    }

    fun setFavorite(airport: AirportListDataModel, favorite: Boolean) {
        actions.setFavorite(airport.siteNumber, favorite, airport.code)
    }
}
