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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.permissions.rememberLocationHost
import com.nadmm.airports.ui.map.MapOrigin
import com.nadmm.airports.utils.NetworkUtils
import kotlinx.serialization.Serializable

internal sealed interface WeatherOrigin {
    data object Device : WeatherOrigin

    @Serializable
    data class Fixed(
        val area: MapOrigin, val altitude: Double, val id: String, val isStation: Boolean,
    ) : WeatherOrigin
}

/** A missing fixed origin must never turn into a request for the user's position. */
internal fun fixedWeatherOrigin(
    id: String, latitude: Double?, longitude: Double?, radius: Int, isStation: Boolean, altitudeMeters: Double = 0.0,
): WeatherOrigin.Fixed? {
    if (id.isBlank() || latitude == null || latitude !in -90.0..90.0 ||
        longitude == null || longitude !in -180.0..180.0 || radius <= 0 || !altitudeMeters.isFinite()
    ) return null
    return WeatherOrigin.Fixed(MapOrigin(latitude, longitude, radius), altitudeMeters, id.trim(), isStation)
}

/** Each list owns its query and positions. Only the device entry can request location. */
@Composable
internal fun ActivityBase.WeatherScreen(
    origin: WeatherOrigin, session: WeatherSession, navigate: () -> Unit, open: (String) -> Unit,
    airport: AirportWeatherList? = null, search: (() -> Unit)? = null,
) {
    val model = viewModel {
        WeatherViewModel(application, session, createSavedStateHandle(), airport?.initial?.order ?: WeatherOrder.DISTANCE)
    }
    val host = when (origin) {
        WeatherOrigin.Device -> {
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.resumeDevice() }
            rememberLocationHost(
                onPosition = { model.locate(it, prefNearbyRadius) },
                onUnavailable = model::locationUnavailable,
            )
        }
        is WeatherOrigin.Fixed -> {
            key(origin) {
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.loadFixed(origin, airport?.stations) }
            }
            null
        }
    }
    WeatherLists(
        model, fixedOrigin = origin as? WeatherOrigin.Fixed, locationHost = host,
        alwaysNearby = prefAlwaysShowNearby, navigate = navigate,
        search = search, open = open, airport = airport,
        savedOnly = { !NetworkUtils.canDownloadData(this) },
    )
}
