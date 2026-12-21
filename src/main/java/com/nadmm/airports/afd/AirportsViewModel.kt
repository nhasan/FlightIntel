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
import com.nadmm.airports.providers.AirportsProvider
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class AirportPageState(
    val results: AirportResults? = null,
    val message: String? = null,
    val query: String? = null,
)

/** Each tab owns its controls. A new location or favorite set only replaces the rows. */
internal class AirportPage(private val scope: CoroutineScope, val nearest: Boolean = false) {
    private val initial = AirportOptions(if (nearest) AirportOrder.DISTANCE else AirportOrder.NAME)
    private val options = MutableStateFlow(initial)
    private val rows = MutableStateFlow<List<AirportListDataModel>?>(null)
    private val message = MutableStateFlow<String?>(null)
    private var job: Job? = null
    private val query = MutableStateFlow<String?>(null)

    val state = combine(rows, options, message, query) { airports, selection, status, term ->
        AirportPageState(airports?.let { AirportResults(it, selection) }, status, term)
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(5_000), AirportPageState())

    fun select(value: AirportOptions) {
        options.value = value
    }

    fun showMessage(text: String) {
        job?.cancel()
        rows.value = null
        message.value = text
    }

    fun load(term: String? = null, read: () -> List<AirportListDataModel>?) {
        job?.cancel()
        if (term != query.value) {
            rows.value = null
            options.value = initial
            query.value = term
        }
        message.value = null
        job = scope.launch {
            val airports = withContext(Dispatchers.IO) {
                try {
                    read()
                } catch (_: SQLiteException) {
                    null
                }
            }
            rows.value = airports
            if (airports == null) message.value = "Airport data is unavailable."
        }
    }
}

internal data class FavoriteNotice(val text: String, val removed: AirportListDataModel? = null)

internal class AirportsViewModel(application: Application) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    val favoriteIds = db.favoriteAirportIds.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val notices = Channel<FavoriteNotice>(Channel.CONFLATED)
    val favoriteNotices = notices.receiveAsFlow()

    val nearby = AirportPage(viewModelScope, nearest = true)
    val search = AirportPage(viewModelScope)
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
        }.withCardDetails(database)
    }

    fun loadNearby(reference: Location, radius: Int, excludeSite: String?) {
        val location = Location(reference)
        nearby.load {
            val database = db.getDatabase(DatabaseManager.DB_FADDS) ?: return@load null
            NearbyAirportsCursor(database, location, radius, null).airportRows()
                .filter { it.siteNumber != excludeSite && it.distance != null && it.distance <= radius }
                .withCardDetails(database)
        }
    }

    fun searchFor(term: String) {
        search.load(term) {
            val database = db.getDatabase(DatabaseManager.DB_FADDS) ?: return@load null
            getApplication<Application>().contentResolver.query(
                AirportsProvider.CONTENT_URI, null, null, arrayOf(term), null,
            )?.airportRows()?.withCardDetails(database)
        }
    }

    fun setFavorite(airport: AirportListDataModel, favorite: Boolean) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                try {
                    if (favorite) db.addToFavoriteAirports(airport.siteNumber)
                    else db.removeFromFavoriteAirports(airport.siteNumber)
                } catch (_: SQLiteException) {
                    false
                }
            }
            if (!success) notices.send(FavoriteNotice("Couldn’t update favorites."))
            else if (!favorite) notices.send(FavoriteNotice("${airport.code} removed from favorites", airport))
        }
    }
}
