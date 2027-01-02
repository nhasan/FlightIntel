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

import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.afd.AirportListOrigin
import com.nadmm.airports.afd.AirportOrigin
import com.nadmm.airports.utils.FormatUtils
import kotlin.math.abs
import kotlin.math.roundToInt

/** Keep published elevation separate from the zero altitude used for navigation when it is missing. */
internal data class WeatherAirport(val origin: AirportListOrigin.Fixed, val name: String, val elevationFeet: Float?) {
    val title = listOf(origin.code, name).filter(String::isNotBlank).joinToString(" · ")

    fun elevationDifference(stationFeet: Int?): String? {
        if (stationFeet == null || elevationFeet == null || !elevationFeet.isFinite()) return null
        val difference = stationFeet - elevationFeet.roundToInt()
        if (difference == 0) return "Same elevation as ${origin.code}"
        val direction = if (difference > 0) "higher" else "lower"
        return "${FormatUtils.formatFeet(abs(difference).toFloat())} $direction than ${origin.code}"
    }
}

internal fun AirportListDataModel.weatherAirport(): WeatherAirport? =
    fixedOrigin()?.let { WeatherAirport(it, name, elevation) }

internal data class StationPosition(
    val course: String,
    val airportTitle: String? = null,
    val elevationDifference: String? = null,
)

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

    /** Airport preview, List and Map already have the distance and magnetic course. */
    fun airportPosition(
        airport: WeatherAirport, distance: Float? = this.distance, bearing: Float? = this.bearing,
    ): StationPosition? {
        if (isAt(airport.origin.code) || distance == 0f) return StationPosition("On-site")
        if (distance == null || !distance.isFinite() || distance < 0 || bearing == null || !bearing.isFinite()) return null
        return StationPosition(
            FormatUtils.formatDistanceAndCourse(distance, bearing), airport.title, airport.elevationDifference(elevationFeet),
        )
    }

    /** The station picker can select a station well outside the nearby list. */
    fun fromAirport(airport: WeatherAirport): StationPosition? {
        if (isAt(airport.origin.code)) return StationPosition("On-site")
        if (latitude == null || latitude !in -90.0..90.0 || longitude == null || longitude !in -180.0..180.0) return null
        val offset = AirportOrigin(airport.origin.location()).measure(latitude, longitude)
        return airportPosition(airport, offset.distance, offset.bearing)
    }

    val elevation: String?
        get() = elevationFeet?.let { FormatUtils.formatFeetMsl(it.toFloat()).replace(' ', '\u00a0') }
}

internal data class StationDetails(val station: WeatherStation, val remarks: List<String>)
