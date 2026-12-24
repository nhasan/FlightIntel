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

package com.nadmm.airports.afd.ils

import android.database.sqlite.SQLiteDatabase
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.data.DatabaseManager.Ils1
import com.nadmm.airports.data.DatabaseManager.Ils2
import com.nadmm.airports.data.DatabaseManager.Ils3
import com.nadmm.airports.data.DatabaseManager.Ils4
import com.nadmm.airports.data.DatabaseManager.Ils5
import com.nadmm.airports.data.DatabaseManager.Ils6
import com.nadmm.airports.utils.FormatUtils

/** Every ILS table uses the same key. Opposite ends can share a frequency and DME channel. */
internal const val ILS_MATCH = "${Ils1.SITE_NUMBER} = ? AND ${Ils1.RUNWAY_ID} = ? AND ${Ils1.ILS_TYPE} = ?"

internal fun SQLiteDatabase.ilsDetails(overview: AirportOverview, end: String, type: String): IlsDetails? {
    val args = arrayOf(overview.airport.siteNumber, end, type)
    fun <T : Any> rows(table: String, read: (IlsRow) -> T?) =
        query(table, null, ILS_MATCH, args, null, null, "_id").use { cursor ->
            val row = IlsRow { cursor.getString(cursor.getColumnIndexOrThrow(it)) }
            buildList {
                while (cursor.moveToNext()) read(row)?.let(::add)
            }
        }

    val system = rows(Ils1.TABLE_NAME) { row ->
        Triple(row[Ils1.ILS_ID], row[Ils1.ILS_CATEGORY], magneticCourse(row[Ils1.ILS_MAGNETIC_BEARING]))
    }.firstOrNull() ?: return null
    val [identifier, category, course] = system
    return IlsDetails(
        overview, identifier, category, course,
        localizer = rows(Ils2.TABLE_NAME, IlsRow::localizer).firstOrNull(),
        glideSlope = rows(Ils3.TABLE_NAME, IlsRow::glideSlope).firstOrNull(),
        dme = rows(Ils4.TABLE_NAME, IlsRow::dme).firstOrNull(),
        markers = rows(Ils5.TABLE_NAME, IlsRow::marker).sortedBy { it.name },
        remarks = rows(Ils6.TABLE_NAME) { it[Ils6.ILS_REMARKS] },
    )
}

/** Decode a single FADDS record while the cursor is positioned on it. */
internal class IlsRow(private val read: (String) -> String?) {
    operator fun get(column: String) = read(column)?.trim()?.ifEmpty { null }

    // ILS2 through ILS5 share both status columns. The system type alone never implies equipment.
    private fun status(): EquipmentStatus? {
        val status = get(Ils2.OPERATIONAL_STATUS)
        if (status.equals("Decommissioned", ignoreCase = true)) return null
        return EquipmentStatus(status, get(Ils2.OPERATIONAL_EFFECTIVE_DATE))
    }

    private fun degrees(column: String) = get(column)?.toFloatOrNull()
        ?.takeIf { it.isFinite() && it > 0 }?.let(FormatUtils::formatDegrees)

    private fun frequency(column: String, unit: String = "MHz") = get(column)
        ?.takeIf { it.toDoubleOrNull()?.let { value -> value.isFinite() && value > 0 } == true }
        ?.let { "$it\u00a0$unit" }

    fun localizer() = status()?.let { status ->
        Localizer(
            status, frequency(Ils2.LOCALIZER_FREQUENCY),
            degrees(Ils2.LOCALIZER_COURSE_WIDTH)?.let { "$it (est.)" }, get(Ils2.LOCALIZER_BACK_COURSE_STATUS),
        )
    }

    fun glideSlope() = status()?.let { status ->
        GlideSlope(
            status, degrees(Ils3.GLIDE_SLOPE_ANGLE), frequency(Ils3.GLIDE_SLOPE_FREQUENCY),
            get(Ils3.GLIDE_SLOPE_TYPE)?.takeUnless { it.equals("GLIDE SLOPE", ignoreCase = true) },
        )
    }

    fun dme() = status()?.let { Dme(it, get(Ils4.DME_CHANNEL)) }

    fun marker(): Marker? {
        val status = status() ?: return null
        val name = when (get(Ils5.MARKER_TYPE)) {
            "IM" -> "Inner marker"
            "MM" -> "Middle marker"
            "OM" -> "Outer marker"
            else -> return null
        }
        val distance = get(Ils5.MARKER_DISTANCE)?.toIntOrNull()?.takeIf { it >= 0 }
        return Marker(
            name, status, get(Ils5.MARKER_BEACON_ID), get(Ils5.MARKER_BEACON_NAME),
            frequency(Ils5.MARKER_BEACON_FREQUENCY, "kHz"), distance?.let { FormatUtils.formatFeet(it.toFloat()) },
        )
    }
}
