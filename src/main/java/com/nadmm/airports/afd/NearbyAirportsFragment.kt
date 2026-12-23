/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import android.content.Intent
import android.location.Location
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.viewModels
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.LocationFragmentBase
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.ui.composeView

/** Hosts both home tabs, or a single nearby list when opened from Airport Details. */
class NearbyAirportsFragment : LocationFragmentBase() {
    private val model: AirportsViewModel by viewModels()
    private var lastRadius by mutableIntStateOf(0)
    private var waitingForFix = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // On the home screen wait for the initial tab before requesting location.
        if (isLocationUpdateEnabled) locationUse = LocationUse.INACTIVE
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val code = arguments?.getString(Airports.ICAO_CODE)?.takeIf { it.isNotBlank() }
            ?: arguments?.getString(Airports.FAA_CODE)
        AirportLists(
            model, ::openAirport,
            fixedOrigin = if (isLocationUpdateEnabled) null else
                listOfNotNull(code, "${lastRadius.takeIf { it > 0 } ?: nearbyRadius} NM").joinToString(" · "),
            navigate = if (isLocationUpdateEnabled) activityBase::openNavDrawer
                else activityBase.onBackPressedDispatcher::onBackPressed,
            search = { startActivity(Intent(requireContext(), SearchActivity::class.java)) },
            alwaysNearby = activityBase.prefAlwaysShowNearby,
            onTabChanged = { nearby, hasFavorites ->
                locationUse = when {
                    nearby -> LocationUse.REQUIRED
                    hasFavorites -> LocationUse.OPTIONAL
                    else -> LocationUse.INACTIVE
                }
            },
        )
    }

    override fun onLocationUpdate(location: Location) {
        // Also refresh after a radius change or a permission grant with a stationary fix.
        if (lastLocation != null && (waitingForFix || lastRadius != nearbyRadius)) {
            load(location)
        }
    }

    override fun startLocationTask() {
        lastLocation?.let(::load)
    }

    private fun load(location: Location) {
        waitingForFix = false
        lastRadius = nearbyRadius
        if (isLocationUpdateEnabled) model.setFavoriteLocation(location)
        model.loadNearby(location, nearbyRadius, arguments?.getString(Airports.SITE_NUMBER))
    }

    override fun showLocationMessage(message: String) {
        waitingForFix = true
        model.setFavoriteLocation(null)
        model.nearby.reset(message)
    }
}

internal fun FragmentBase.openAirport(airport: AirportListDataModel) {
    startActivity(Intent(requireContext(), AirportActivity::class.java).apply {
        putExtra(Airports.SITE_NUMBER, airport.siteNumber)
        putExtra(Airports.FAA_CODE, airport.faa)
        putExtra(Airports.ICAO_CODE, airport.icao)
    })
}
