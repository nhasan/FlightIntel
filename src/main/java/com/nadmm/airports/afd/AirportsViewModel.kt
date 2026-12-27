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
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.RecentSearches
import com.nadmm.airports.data.searchTerm
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapOrigin
import com.nadmm.airports.utils.DbUtils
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

internal data class AirportPageState(
    val results: AirportResults? = null,
    val message: String? = null,
    val request: AirportSearch? = null,
    val origin: MapOrigin? = null,
)

/** Each source owns its controls, map selection and camera across List and Map. */
internal class AirportPage(
    private val scope: CoroutineScope,
    defaultOrder: AirportOrder = AirportOrder.NAME,
) {
    private data class Data(
        val request: AirportSearch? = null,
        val rows: List<AirportListDataModel>? = null,
        val message: String? = null,
        val origin: MapOrigin? = null,
    )

    val map = FacilityMapState()
    val orders = AirportOrder.entries.filter {
        when (it) {
            AirportOrder.DISTANCE, AirportOrder.RELEVANCE -> it == defaultOrder
            else -> true
        }
    }
    private val initial = AirportOptions(defaultOrder)
    private val options = MutableStateFlow(initial)
    private val data = MutableStateFlow(Data())
    private var job: Job? = null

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
        data.value = Data()
        map.recenter()
    }

    fun load(
        request: AirportSearch? = null, origin: MapOrigin? = null, read: () -> List<AirportListDataModel>?,
    ) {
        // Keep filters, scroll position and any in-flight lookup on rotation.
        if (request != null && request == data.value.request && data.value.message == null) return
        job?.cancel()
        if (request != data.value.request) options.value = initial
        if (request != null || data.value.message != null) data.value = Data(request)
        job = scope.launch {
            val airports = withContext(Dispatchers.IO) {
                try {
                    read()
                } catch (_: SQLiteException) {
                    null
                }
            }
            data.value = if (airports == null) Data(request, message = "Airport data is unavailable.")
                else Data(request, airports, origin = origin)
        }
    }
}

internal data class FavoriteNotice(val text: String, val removed: AirportListDataModel? = null)

internal class AirportsViewModel(application: Application) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    val history by lazy { RecentSearches(application, RecentSearches.Source.AIRPORTS) }
    val favoriteIds by lazy { db.favoriteAirportIds.stateIn(viewModelScope, SharingStarted.Eagerly, null) }
    private val notices = Channel<FavoriteNotice>(Channel.CONFLATED)
    val favoriteNotices = notices.receiveAsFlow()

    val nearby = AirportPage(viewModelScope, AirportOrder.DISTANCE)
    val search = AirportPage(viewModelScope, AirportOrder.RELEVANCE)
    private val favoriteLocation = MutableStateFlow<Location?>(null)
    val favorites by lazy {
        val page = AirportPage(viewModelScope)
        viewModelScope.launch {
            combine(favoriteIds.filterNotNull(), favoriteLocation, ::Pair)
                .collect { [sites, location] -> page.load { favoriteRows(sites, location) } }
        }
        page
    }

    fun setFavoriteLocation(location: Location?) {
        favoriteLocation.value = location?.let(::Location)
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

    fun loadNearby(reference: Location, radius: Int, excludeSite: String?) {
        val location = Location(reference)
        nearby.load(origin = MapOrigin(location.latitude, location.longitude, radius)) {
            val database = db.getDatabase(DatabaseManager.DB_FADDS) ?: return@load null
            val box = DbUtils.getBoundingBoxSelection(
                Airports.REF_LATTITUDE_DEGREES, Airports.REF_LONGITUDE_DEGREES, location, radius,
            )
            AirportsCursorHelper.query(database, box.first, box.second).airportRows(AirportOrigin(location))
                .filter { it.siteNumber != excludeSite && it.distance != null && it.distance <= radius }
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
        search.load(request) { db.getDatabase(DatabaseManager.DB_FADDS)?.let(request::find) }
    }

    fun setFavorite(airport: AirportListDataModel, favorite: Boolean) {
        viewModelScope.launch {
            val success = db.setAirportFavorite(airport.siteNumber, favorite)
            if (!success) notices.send(FavoriteNotice("Couldn’t update favorites."))
            else if (!favorite) notices.send(FavoriteNotice("${airport.code} removed from favorites", airport))
        }
    }
}

internal suspend fun DatabaseManager.setAirportFavorite(site: String, favorite: Boolean) = withContext(Dispatchers.IO) {
    try {
        if (favorite) addToFavoriteAirports(site) else removeFromFavoriteAirports(site)
    } catch (_: SQLiteException) {
        false
    }
}
