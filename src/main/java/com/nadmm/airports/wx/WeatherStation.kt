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

import com.nadmm.airports.afd.AirportListOrigin
import com.nadmm.airports.afd.AirportOrigin
import com.nadmm.airports.afd.AirportPosition
import com.nadmm.airports.utils.FormatUtils

/** Position is relative to the device, airport or searched station. Wind uses the station's declination. */
internal data class WeatherStation(
    val id: String,
    val name: String,
    val location: String,
    val sensor: String,
    val elevationFeet: Int?,
    val frequency: String,
    val phone: String,
    val declination: Float,
    val distance: Float? = null,
    val bearing: Float? = null,
    val commissionedSensor: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isSearchOrigin: Boolean = false,
) {
    val subtitle = listOf(location, sensor).filter(String::isNotBlank).joinToString("\u00a0· ")
    val position = when {
        distance == 0f -> "On-site"
        distance != null && bearing != null -> FormatUtils.formatDistanceAndCourse(distance, bearing)
        else -> null
    }

    // The station sensor and the airport reference point can have slightly different coordinates.
    fun positionFrom(originId: String?): String? =
        if (isAt(originId)) "On-site" else position

    private fun isAt(code: String?) = code != null && (id == code || id == "K$code")

    /** The station picker can select a station well outside the nearby list. */
    fun fromAirport(airport: AirportListOrigin.Fixed): String? {
        if (isAt(airport.code)) return "On-site"
        if (latitude == null || latitude !in -90.0..90.0 || longitude == null || longitude !in -180.0..180.0) return null
        val offset = AirportOrigin(airport.location()).measure(latitude, longitude)
        return airportPosition(airport.code, offset)
    }

    val elevation: String?
        get() = elevationFeet?.let { FormatUtils.formatFeetMsl(it.toFloat()).replace(' ', '\u00a0') }
}

internal fun airportPosition(code: String, offset: AirportPosition): String =
    if (offset.distance == 0f) "On-site"
    else "From $code · ${FormatUtils.formatDistanceAndCourse(offset.distance, offset.bearing)}"

internal data class StationDetails(val station: WeatherStation, val remarks: List<String>)
