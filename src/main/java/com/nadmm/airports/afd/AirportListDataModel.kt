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

private val militaryOwnershipTypes = setOf("MA", "MN", "MR", "CG")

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
    val ownershipType: String = "",
    val jointUseCode: String = "",
    val mapRunways: List<AirportRunway> = emptyList(),
    val beaconSchedule: String = "",
    val boundaryCenter: String = "",
    val foreignMapSymbol: Boolean = false,
    val isSearchOrigin: Boolean = false,
) {
    val code = icao?.takeIf { it.isNotBlank() } ?: faa
    val location = listOf(city, state).filter(String::isNotBlank).joinToString(", ")
    val operational = status == "O"
    val showMilitaryBadge = use == "PR" && ownershipType in militaryOwnershipTypes
    val showJointUseBadge = jointUseCode == "Y"
    val hasUseBadge get() = showMilitaryBadge || showJointUseBadge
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
            if (!hasUseBadge) {
                add(when (use) {
                    "PU" -> "Public"
                    "PR" -> "Private"
                    else -> "Use\u00a0unknown"
                })
            }
            // Search and favorites without a fix have no distance line.
            if (distance == null || bearing == null) elevationLabel?.let(::add)
        }.joinToString("\u00a0· ")

    val position: String?
        get() = if (distance != null && bearing != null) {
            FormatUtils.formatDistanceAndCourse(distance, bearing)
        } else null

    /** Android locations use meters. A missing field position must stay missing on nearby screens. */
    private val altitudeMeters get() = (elevation?.takeIf(Float::isFinite) ?: 0f) * 0.3048

    fun fixedOrigin() = fixedAirportOrigin(siteNumber, icao, faa, latitude, longitude, altitudeMeters)
}

/** Reading SQLite REAL coordinates as strings rounds them to six significant digits on Android. */
internal fun Cursor.coordinate(index: Int): Double? = when (getType(index)) {
    Cursor.FIELD_TYPE_FLOAT, Cursor.FIELD_TYPE_INTEGER -> getDouble(index)
    Cursor.FIELD_TYPE_STRING -> getString(index)?.trim()?.toDoubleOrNull()
    else -> null
}

/** Read the column indices once for a list or the current Airport Details row. */
internal class AirportRowReader(private val cursor: Cursor) {
    private val site = cursor.getColumnIndexOrThrow(Airports.SITE_NUMBER)
    private val icao = cursor.getColumnIndexOrThrow(Airports.ICAO_CODE)
    private val faa = cursor.getColumnIndexOrThrow(Airports.FAA_CODE)
    private val name = cursor.getColumnIndexOrThrow(Airports.FACILITY_NAME)
    private val city = cursor.getColumnIndexOrThrow(Airports.ASSOC_CITY)
    private val state = cursor.getColumnIndexOrThrow(Airports.ASSOC_STATE)
    private val use = cursor.getColumnIndexOrThrow(Airports.FACILITY_USE)
    private val ownership = cursor.getColumnIndexOrThrow(Airports.OWNERSHIP_TYPE)
    private val jointUse = cursor.getColumnIndexOrThrow(Airports.CIVIL_MILITARY_JOINT_USE)
    private val tower = cursor.getColumnIndexOrThrow(Airports.TOWER_ON_SITE)
    private val lighting = cursor.getColumnIndexOrThrow(Airports.LIGHTING_SCHEDULE)
    private val beacon = cursor.getColumnIndexOrThrow(Airports.BEACON_LIGHTING_SCHEDULE)
    private val center = cursor.getColumnIndexOrThrow(Airports.BOUNDARY_ARTCC_ID)
    private val status = cursor.getColumnIndexOrThrow(Airports.STATUS_CODE)
    private val elevation = cursor.getColumnIndexOrThrow(Airports.ELEVATION_MSL)
    private val ctaf = cursor.getColumnIndexOrThrow(Airports.CTAF_FREQ)
    private val unicom = cursor.getColumnIndexOrThrow(Airports.UNICOM_FREQS)
    private val fuel = cursor.getColumnIndexOrThrow(Airports.FUEL_TYPES)
    private val latitude = cursor.getColumnIndexOrThrow(Airports.REF_LATTITUDE_DEGREES)
    private val longitude = cursor.getColumnIndexOrThrow(Airports.REF_LONGITUDE_DEGREES)
    private fun text(index: Int) = cursor.getString(index).orEmpty().trim()

    fun read(origin: AirportOrigin? = null): AirportListDataModel {
        val lat = cursor.coordinate(latitude)?.takeIf { it in -90.0..90.0 }
        val lon = cursor.coordinate(longitude)?.takeIf { it in -180.0..180.0 }
        val position = if (lat != null && lon != null) origin?.measure(lat, lon) else null
        return AirportListDataModel(
            siteNumber = text(site), icao = text(icao).ifEmpty { null }, faa = text(faa),
            name = text(name), city = text(city), state = text(state),
            use = text(use), tower = text(tower), status = text(status),
            ownershipType = text(ownership), jointUseCode = text(jointUse),
            elevation = text(elevation).toFloatOrNull(),
            ctaf = text(ctaf), unicom = text(unicom), fuel = cursor.getString(fuel).orEmpty(),
            distance = position?.distance, bearing = position?.bearing,
            latitude = lat, longitude = lon, lightingSchedule = text(lighting), beaconSchedule = text(beacon),
            boundaryCenter = text(center),
        )
    }
}

internal fun Cursor.airportRows(origin: AirportOrigin? = null): List<AirportListDataModel> = use { cursor ->
    val rows = AirportRowReader(cursor)
    buildList(count) {
        while (cursor.moveToNext()) add(rows.read(origin))
    }
}
