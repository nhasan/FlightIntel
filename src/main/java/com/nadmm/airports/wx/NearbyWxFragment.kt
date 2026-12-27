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
package com.nadmm.airports.wx

import android.content.ActivityNotFoundException
import android.content.Intent
import android.location.Location
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.net.toUri
import androidx.fragment.app.viewModels
import com.nadmm.airports.LocationFragmentBase
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.drawerView
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.wx.search.StationSearchActivity

/** Weather home follows the device. Airport Details and station search supply a fixed origin. */
class NearbyWxFragment : LocationFragmentBase() {
    private val model: WeatherViewModel by viewModels()
    private var lastRadius: Int? = null
    private var waitingForFix = false
    private val radius: Int
        get() = arguments?.getInt(LocationColumns.RADIUS, nearbyRadius) ?: nearbyRadius
    private val stationId: String?
        get() = arguments?.getString(NoaaService.STATION_ID)
    private val originId: String?
        get() = stationId ?: arguments?.getString(Airports.ICAO_CODE)?.takeIf { it.isNotBlank() }
            ?: arguments?.getString(Airports.FAA_CODE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isLocationUpdateEnabled) locationUse = LocationUse.INACTIVE
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = drawerView(DrawerDestination.WEATHER, isLocationUpdateEnabled) { navigate ->
        WeatherLists(
            model, fixedRadius = radius.takeUnless { isLocationUpdateEnabled }, originId = originId,
            startOnMap = stationId != null,
            alwaysNearby = activityBase.prefAlwaysShowNearby,
            navigate = navigate,
            search = { startActivity(Intent(requireContext(), StationSearchActivity::class.java)) },
            onSourceChanged = { nearby, hasFavorites ->
                locationUse = when {
                    nearby -> LocationUse.REQUIRED
                    hasFavorites -> LocationUse.OPTIONAL
                    else -> LocationUse.INACTIVE
                }
            },
            savedOnly = ::savedOnly,
            open = { id ->
                startActivity(Intent(requireContext(), WxDetailActivity::class.java).apply {
                    putExtra(NoaaService.STATION_ID, id)
                })
            },
            dial = { number ->
                val uri = "tel:${DataUtils.decodePhoneNumber(number)}".toUri()
                try {
                    startActivity(Intent(Intent.ACTION_DIAL, uri))
                } catch (_: ActivityNotFoundException) {
                    model.actions.dialUnavailable()
                }
            },
        )
    }

    private fun savedOnly() = !NetworkUtils.canDownloadData(activityBase)

    override fun onLocationUpdate(location: Location) {
        if (lastLocation != null && (waitingForFix || lastRadius != radius)) load(location)
    }

    override fun startLocationTask() {
        lastLocation?.let(::load)
    }

    private fun load(location: Location) {
        waitingForFix = false
        lastRadius = radius
        model.locate(location, radius, device = isLocationUpdateEnabled, searchOriginId = stationId)
    }

    override fun showLocationMessage(message: String) {
        waitingForFix = true
        model.locationUnavailable(message)
    }
}
