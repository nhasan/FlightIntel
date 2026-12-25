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

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.location.Location
import com.nadmm.airports.afd.navaid.navaidFrequency
import com.nadmm.airports.afd.navaid.outletFrequencies
import com.nadmm.airports.data.DatabaseManager.Com
import com.nadmm.airports.data.DatabaseManager.Nav1
import com.nadmm.airports.utils.DbUtils
import com.nadmm.airports.utils.FormatUtils

internal class FssOutlet(
    val ident: String,
    val name: String,
    val radio: String,
    val frequencies: List<String>,
    val position: AirportPosition,
    val navaid: AirportDestination.Navaid?,
    val tuning: AirportFact?,
) {
    val location = if (position.distance < 1f) "On-site"
        else FormatUtils.formatDistanceAndCourse(position.distance, position.bearing)
}

internal fun fssSummary(count: Int?, radius: Int): String = when (count) {
    null -> "Unavailable"
    0 -> "None within $radius NM"
    else -> "$count within $radius NM"
}

internal fun fssOutlet(
    position: AirportPosition, navaidRow: Long?, text: (String) -> String,
): FssOutlet {
    val id = text(Com.COMM_OUTLET_ID)
    val type = text(Com.COMM_OUTLET_TYPE)
    val station = text(Com.FSS_NAME).ifBlank { text(Com.FSS_IDENT) }
    val channels = outletFrequencies(text(Com.COMM_OUTLET_FREQS)).distinct()
    val navId = text(Com.ASSOC_NAVAID_ID)
    val navType = text(Nav1.NAVAID_TYPE)
    val navaid = if (navaidRow != null && navId.isNotEmpty() && navType.isNotEmpty()) {
        AirportDestination.Navaid(navaidRow, navId, navType, text(Nav1.NAVAID_NAME))
    } else null
    val name = if (navaid != null) {
        listOfNotNull(navaid.ident.takeUnless { it == id }, navaid.name, navaid.type)
    } else {
        listOf(text(Com.COMM_OUTLET_CALL), type)
    }
    val tuning = navaid?.let {
        val vor = navType == "VOR" || navType == "VOR/DME" || navType == "VORTAC"
        // Chart Supplement, 24 Dec 2026, NC p. 360 (ABR) and AK p. 134 (HOM).
        // Co-location alone doesn't establish a split radio channel.
        val split = vor && text(Nav1.VOICE_FEATURE) == "Y" && channels.any { it.endsWith('R') } &&
            channels.none { it.endsWith('T') }
        val label = if (vor) "VOR frequency" else "Navaid frequency"
        navaidFrequency(navType, text(Nav1.NAVAID_FREQUENCY), transmitOnly = split)?.let { AirportFact(label, it) }
    }
    return FssOutlet(
        ident = id, name = name.filter(String::isNotBlank).joinToString(" "),
        radio = if (station.isEmpty()) "" else "$station Radio",
        frequencies = channels, position = position, navaid = navaid, tuning = tuning,
    )
}

/** COM identifies an associated navaid by ID only. Preserve the outlet when that ID is ambiguous. */
internal fun SQLiteDatabase.nearbyFssOutlets(field: AirportField, radius: Int): List<FssOutlet>? {
    val airport = field.overview.airport
    if (airport.latitude == null || airport.longitude == null) return null
    // Airport Details keeps elevation in feet. The magnetic field model takes meters.
    val origin = AirportOrigin(Location(field.location).apply { altitude *= 0.3048 })
    val tables = "${Com.TABLE_NAME} c LEFT JOIN ${Nav1.TABLE_NAME} n ON n._id = (" +
        "SELECT CASE WHEN COUNT(*) = 1 THEN MIN(_id) END FROM ${Nav1.TABLE_NAME} " +
        "WHERE ${Nav1.NAVAID_ID} = c.${Com.ASSOC_NAVAID_ID} AND ${Nav1.NAVAID_TYPE} <> 'VOT')"
    val columns = arrayOf(
        "c.*", "n._id AS nav_row", "n.${Nav1.NAVAID_TYPE}", "n.${Nav1.NAVAID_NAME}",
        "n.${Nav1.NAVAID_FREQUENCY}", "n.${Nav1.VOICE_FEATURE}",
    )
    // Pad the bounding box as in Nearby Navaids. Apply the user's radius before rounding.
    return try {
        DbUtils.getBoundingBoxCursor(
            this, tables, columns, Com.COMM_OUTLET_LATITUDE_DEGREES, Com.COMM_OUTLET_LONGITUDE_DEGREES,
            field.location, radius + 1,
        ).use { cursor ->
            fun text(column: String) = cursor.getString(cursor.getColumnIndexOrThrow(column)).orEmpty().trim()
            val latitude = cursor.getColumnIndexOrThrow(Com.COMM_OUTLET_LATITUDE_DEGREES)
            val longitude = cursor.getColumnIndexOrThrow(Com.COMM_OUTLET_LONGITUDE_DEGREES)
            val navRow = cursor.getColumnIndexOrThrow("nav_row")
            buildList {
                while (cursor.moveToNext()) {
                    val lat = cursor.coordinate(latitude) ?: continue
                    val lon = cursor.coordinate(longitude) ?: continue
                    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
                    val position = origin.measure(lat, lon)
                    if (position.distance > radius) continue
                    val rowId = if (cursor.isNull(navRow)) null else cursor.getLong(navRow)
                    add(fssOutlet(position, rowId, ::text))
                }
            }.sortedWith(compareBy<FssOutlet> { it.position.distance }.thenBy { it.ident })
        }
    } catch (_: SQLiteException) {
        null
    }
}
