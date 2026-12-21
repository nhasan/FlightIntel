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
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.GeoUtils
import java.util.Locale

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
) {
    val code = icao?.takeIf { it.isNotBlank() } ?: faa
    val operational = status == "O"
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
            val location = listOf(city, state).filter(String::isNotBlank).joinToString(", ")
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
            "%.1f NM %s · %03.0f°\u00a0M".format(
                Locale.US, distance, GeoUtils.getCardinalDirection(bearing), bearing,
            )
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
    val status = getColumnIndexOrThrow(Airports.STATUS_CODE)
    val elevation = getColumnIndexOrThrow(Airports.ELEVATION_MSL)
    val ctaf = getColumnIndexOrThrow(Airports.CTAF_FREQ)
    val unicom = getColumnIndexOrThrow(Airports.UNICOM_FREQS)
    val fuel = getColumnIndexOrThrow(Airports.FUEL_TYPES)
    val distance = getColumnIndex(LocationColumns.DISTANCE)
    val bearing = getColumnIndex(LocationColumns.BEARING)
    val latitude = getColumnIndex(Airports.REF_LATTITUDE_DEGREES)
    val longitude = getColumnIndex(Airports.REF_LONGITUDE_DEGREES)
    fun text(index: Int) = cursor.getString(index).orEmpty().trim()
    buildList(count) {
        while (cursor.moveToNext()) {
            val position = if (origin != null && latitude >= 0 && longitude >= 0 &&
                !cursor.isNull(latitude) && !cursor.isNull(longitude)
            ) origin.measure(cursor.getDouble(latitude), cursor.getDouble(longitude)) else null
            add(AirportListDataModel(
                siteNumber = text(site), icao = text(icao).ifEmpty { null }, faa = text(faa),
                name = text(name), city = text(city), state = text(state),
                use = text(use), tower = text(tower), status = text(status),
                elevation = text(elevation).toFloatOrNull(),
                ctaf = text(ctaf), unicom = text(unicom), fuel = cursor.getString(fuel).orEmpty(),
                distance = if (distance >= 0) cursor.getFloat(distance) else position?.distance,
                bearing = if (bearing >= 0) cursor.getFloat(bearing) else position?.bearing,
            ))
        }
    }
}
