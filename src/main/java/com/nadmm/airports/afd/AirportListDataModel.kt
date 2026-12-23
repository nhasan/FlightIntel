/*
 * FlightIntel for Pilots
 *
 * Copyright 2025-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import android.database.Cursor
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils

/** An airport row shared by the device, airport-relative, favorites and search lists. */
internal data class AirportListDataModel(
    val siteNumber: String,
    val icao: String?,
    val faa: String,
    val name: String,
    val city: String,
    val state: String,
    val use: String,
    val tower: String,
    val status: String,
    val elevation: Float?,
    val ctaf: String,
    val unicom: String,
    val fuel: String,
    val distance: Float? = null,
    val bearing: Float? = null,
    val channels: AirportChannels? = null,
    val longestRunway: AirportRunway? = null,
    val largestHelipad: AirportHelipad? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val lightingSchedule: String = "",
    val hasRunwayLights: Boolean = false,
    val rightTraffic: List<String> = emptyList(),
    val towerHours: String = "",
    val weatherChannel: AirportWeatherChannel? = null,
) {
    val code = icao?.takeIf { it.isNotBlank() } ?: faa
    val location = listOf(city, state).filter(String::isNotBlank).joinToString(", ")
    val operational = status == "O"
    val partTimeTower = tower == "Y" && towerHours.isNotBlank() &&
        towerHours != "24" && !towerHours.startsWith("SEE ")

    // The sectional and card list all published right-traffic ends, including those on shorter runways.
    val rightTrafficLabel = if (
        operational && use == "PU" && !siteNumber.endsWith('H') &&
        (tower == "N" || partTimeTower) && rightTraffic.isNotEmpty()
    ) rightTraffic.joinToString(",", prefix = "RP ") else null

    val landingAreaLabel: String?
        get() = when {
            !operational -> null
            siteNumber.endsWith('H') && largestHelipad != null -> largestHelipad.label
            else -> longestRunway?.label
        }

    val frequencies = buildList {
        if (!operational) return@buildList
        if (tower == "Y") {
            channels?.tower?.let { add("TWR $it") }
            channels?.ground?.let { add("GND $it") }
        }
        if (isEmpty()) {
            when {
                ctaf.isNotBlank() -> add("CTAF $ctaf")
                unicom.isNotBlank() -> add("UNICOM $unicom")
            }
        }
        channels?.atis?.let { add("ATIS $it") }
    }
    val fuels = if (operational && fuel.isNotBlank()) {
        DataUtils.decodeFuelTypes(fuel).split(", ").filter(String::isNotBlank)
    } else emptyList()

    val elevationLabel: String?
        get() = if (operational && elevation != null) {
            FormatUtils.formatFeetMsl(elevation).replace(' ', '\u00a0')
        } else null

    val subtitle: String
        get() = buildList {
            val facility = DataUtils.decodeLandingFacilityType(siteNumber)
            if (location.isNotEmpty()) add(location)
            if (facility.isNotBlank() && facility != "Airport") add(facility)
            add(when (use) {
                "PU" -> "Public"
                "PR" -> "Private"
                else -> "Use\u00a0unknown"
            })
            // Search and favorites without a fix have no distance line.
            if (distance == null || bearing == null) elevationLabel?.let(::add)
        }.joinToString("\u00a0· ")

    val position: String?
        get() = if (distance != null && bearing != null) {
            FormatUtils.formatDistanceAndCourse(distance, bearing)
        } else null
}

/** Read the column indices once per query, then close the cursor before publishing the list. */
internal fun Cursor.airportRows(origin: AirportOrigin? = null): List<AirportListDataModel> = use { cursor ->
    val site = getColumnIndexOrThrow(Airports.SITE_NUMBER)
    val icao = getColumnIndexOrThrow(Airports.ICAO_CODE)
    val faa = getColumnIndexOrThrow(Airports.FAA_CODE)
    val name = getColumnIndexOrThrow(Airports.FACILITY_NAME)
    val city = getColumnIndexOrThrow(Airports.ASSOC_CITY)
    val state = getColumnIndexOrThrow(Airports.ASSOC_STATE)
    val use = getColumnIndexOrThrow(Airports.FACILITY_USE)
    val tower = getColumnIndexOrThrow(Airports.TOWER_ON_SITE)
    val lighting = getColumnIndexOrThrow(Airports.LIGHTING_SCHEDULE)
    val status = getColumnIndexOrThrow(Airports.STATUS_CODE)
    val elevation = getColumnIndexOrThrow(Airports.ELEVATION_MSL)
    val ctaf = getColumnIndexOrThrow(Airports.CTAF_FREQ)
    val unicom = getColumnIndexOrThrow(Airports.UNICOM_FREQS)
    val fuel = getColumnIndexOrThrow(Airports.FUEL_TYPES)
    val latitude = getColumnIndexOrThrow(Airports.REF_LATTITUDE_DEGREES)
    val longitude = getColumnIndexOrThrow(Airports.REF_LONGITUDE_DEGREES)
    fun text(index: Int) = cursor.getString(index).orEmpty().trim()
    fun coordinate(index: Int) = when (cursor.getType(index)) {
        Cursor.FIELD_TYPE_FLOAT, Cursor.FIELD_TYPE_INTEGER -> cursor.getDouble(index)
        Cursor.FIELD_TYPE_STRING -> text(index).toDoubleOrNull()
        else -> null
    }
    buildList(count) {
        while (cursor.moveToNext()) {
            val lat = coordinate(latitude)?.takeIf { it in -90.0..90.0 }
            val lon = coordinate(longitude)?.takeIf { it in -180.0..180.0 }
            val position = if (lat != null && lon != null) origin?.measure(lat, lon) else null
            add(AirportListDataModel(
                siteNumber = text(site), icao = text(icao).ifEmpty { null }, faa = text(faa),
                name = text(name), city = text(city), state = text(state),
                use = text(use), tower = text(tower), status = text(status),
                elevation = text(elevation).toFloatOrNull(),
                ctaf = text(ctaf), unicom = text(unicom), fuel = cursor.getString(fuel).orEmpty(),
                distance = position?.distance, bearing = position?.bearing,
                latitude = lat, longitude = lon, lightingSchedule = text(lighting),
            ))
        }
    }
}
