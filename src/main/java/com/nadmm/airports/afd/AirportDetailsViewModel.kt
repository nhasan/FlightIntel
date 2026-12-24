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
import com.nadmm.airports.tfr.NearbyTfrSummary
import com.nadmm.airports.tfr.TfrRepository
import com.nadmm.airports.tfr.TfrSearch
import com.nadmm.airports.wx.metar.Metar
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Live parts of the overview survive a visit to a runway or communications and a rotation. */
internal class AirportDetailsViewModel(application: Application) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    val favoriteIds = db.favoriteAirportIds
    private val errors = Channel<String>(Channel.CONFLATED)
    val messages = errors.receiveAsFlow()

    private val tfrRefresh = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    private val nearby = MutableStateFlow<NearbyTfrSummary?>(null)
    val tfrs = nearby.asStateFlow()
    private val observed = MutableStateFlow<RunwayWind?>(null)
    val wind = observed.asStateFlow()

    fun setFavorite(site: String, favorite: Boolean) {
        viewModelScope.launch {
            if (!db.setAirportFavorite(site, favorite)) errors.send("Couldn’t update favorites.")
        }
    }

    /** Recheck the shared feed on return from the TFR list without changing its seen history. */
    suspend fun watchTfrs(search: TfrSearch) {
        tfrRefresh.onStart { emit(false) }.collect { force ->
            nearby.value = TfrRepository.nearby(getApplication(), search, force)
        }
    }

    fun refreshTfrs() {
        tfrRefresh.tryEmit(true)
    }

    fun updateWind(metar: Metar, airportStation: String, declination: Float) {
        // Ignore nearby stations. An invalid or variable observation for this field clears the previous wind.
        if (metar.stationId == airportStation) observed.value = metar.runwayWind(airportStation, declination)
    }
}
