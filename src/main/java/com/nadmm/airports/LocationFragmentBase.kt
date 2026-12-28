/*
 * FlightIntel for Pilots
 *
 * Copyright 2015-2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports

import android.location.Location
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.core.os.BundleCompat
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.permissions.FACILITY_REFRESH_METERS
import com.nadmm.airports.permissions.LocationHost
import com.nadmm.airports.permissions.NearbyQuery
import com.nadmm.airports.permissions.rememberLocationHost

/** Bridge for Airports and Obstacles while they still own their content in a fragment. */
abstract class LocationFragmentBase : FragmentBase() {
    private var fixedLocation: Location? = null
    private val query by lazy { NearbyQuery(refreshDistanceMeters, Location::distanceTo) }
    protected val isLocationUpdateEnabled get() = fixedLocation == null
    protected val lastLocation get() = fixedLocation ?: query.origin
    protected val nearbyRadius get() = activityBase.prefNearbyRadius

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fixedLocation = arguments?.let {
            BundleCompat.getParcelable(it, LocationColumns.LOCATION, Location::class.java)
        }
    }

    override fun onResume() {
        super.onResume()
        if (fixedLocation != null) startLocationTask()
    }

    @Composable
    internal fun rememberDeviceLocation(): LocationHost? {
        if (!isLocationUpdateEnabled) return null
        return activityBase.rememberLocationHost(
            onPosition = { location ->
                onLocationUpdate(location)
                if (query.update(location, queryRadius)) startLocationTask()
            },
            onUnavailable = {
                query.clear()
                onLocationUnavailable()
            },
        )
    }

    protected abstract fun startLocationTask()
    protected abstract fun onLocationUnavailable()

    /** Obstacles follow every fix on the map but only reload after significant movement. */
    protected open fun onLocationUpdate(location: Location) {}
    protected open val refreshDistanceMeters: Float = FACILITY_REFRESH_METERS
    protected open val queryRadius: Int? get() = nearbyRadius
}
