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

package com.nadmm.airports.afd.navaid

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.location.Location
import android.provider.BaseColumns
import com.nadmm.airports.afd.AirportOrigin
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.afd.coordinate
import com.nadmm.airports.data.DatabaseManager.Com
import com.nadmm.airports.data.DatabaseManager.Nav1
import com.nadmm.airports.data.DatabaseManager.Nav2
import com.nadmm.airports.ui.map.MapOrigin
import com.nadmm.airports.utils.DbUtils
import com.nadmm.airports.utils.FormatUtils

private fun Cursor.text(column: String) = getString(getColumnIndexOrThrow(column)).orEmpty().trim()

/** One airport-relative query. No device location, extra per-marker queries or retained cursors. */
internal class NavaidRepository(private val db: SQLiteDatabase, private val overview: AirportOverview) {
    private val airport = overview.airport
    private val location = Location("").apply {
        latitude = requireNotNull(airport.latitude)
        longitude = requireNotNull(airport.longitude)
        altitude = (airport.elevation ?: 0f) * 0.3048
    }
    private val origin = AirportOrigin(location)

    fun nearby(radius: Int): NearbyNavaids {
        // Pad the spherical bounding box for the ellipsoidal distance check at the edge.
        val rows = DbUtils.getBoundingBoxCursor(
            db, Nav1.TABLE_NAME, Nav1.REF_LATTITUDE_DEGREES, Nav1.REF_LONGITUDE_DEGREES, location, radius + 1,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val row = read(cursor) ?: continue
                    if (row.position.distance <= radius) add(row)
                }
            }
        }
        return NearbyNavaids(overview, MapOrigin(location.latitude, location.longitude, radius), rows)
    }

    private fun read(row: Cursor): Navaid? {
        val latitude = row.coordinate(row.getColumnIndexOrThrow(Nav1.REF_LATTITUDE_DEGREES)) ?: return null
        val longitude = row.coordinate(row.getColumnIndexOrThrow(Nav1.REF_LONGITUDE_DEGREES)) ?: return null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        val ident = row.text(Nav1.NAVAID_ID).ifBlank { return null }
        val type = row.text(Nav1.NAVAID_TYPE)
        val position = origin.measure(latitude, longitude)
        val radial = if (type.hasRadials() && position.distance > 0f) {
            val reverse = FloatArray(2)
            Location.distanceBetween(latitude, longitude, location.latitude, location.longitude, reverse)
            stationRadial(
                reverse[1], row.text(Nav1.MAGNETIC_VARIATION_DEGREES).toIntOrNull(),
                row.text(Nav1.MAGNETIC_VARIATION_DIRECTION),
            )
        } else null
        return Navaid(
            row.getLong(row.getColumnIndexOrThrow(BaseColumns._ID)), ident, type, row.text(Nav1.NAVAID_NAME),
            latitude, longitude, navaidFrequency(type, row.text(Nav1.NAVAID_FREQUENCY)),
            row.text(Nav1.TACAN_CHANNEL).ifBlank { null }, position, radial,
        )
    }

    fun details(rowId: Long, ident: String, type: String, name: String): NavaidDetails? {
        // Guard against a different record occupying the same row after a data cycle change.
        val key = "${BaseColumns._ID} = ? AND ${Nav1.NAVAID_ID} = ? AND ${Nav1.NAVAID_TYPE} = ? AND ${Nav1.NAVAID_NAME} = ?"
        return db.query(Nav1.TABLE_NAME, null, key, arrayOf(rowId.toString(), ident, type, name), null, null, null)
            .use { row ->
                if (!row.moveToFirst()) return null
                val navaid = read(row) ?: return null
                // Old NAV2 data only has ident + type. COM uses the ident and excludes test facilities.
                val matches = db.query(
                    Nav1.TABLE_NAME, arrayOf(Nav1.NAVAID_TYPE), "${Nav1.NAVAID_ID} = ?", arrayOf(ident),
                    null, null, null,
                ).use { types -> buildList { while (types.moveToNext()) add(types.getString(0)) } }
                NavaidDetails(
                    overview, navaid,
                    cityState = listOf(row.text(Nav1.ASSOC_CITY), row.text(Nav1.ASSOC_STATE))
                        .filter(String::isNotBlank).joinToString(", "),
                    use = when (row.text(Nav1.PUBLIC_USE)) {
                        "Y" -> "Public"
                        "N" -> "Private"
                        else -> null
                    },
                    elevation = row.text(Nav1.ELEVATION_MSL).toFloatOrNull()?.takeIf(Float::isFinite)
                        ?.let(FormatUtils::formatFeetMsl),
                    facts = row.facts(navaid),
                    outlets = if (type != "VOT" && matches.count { it != "VOT" } == 1) outlets(ident) else emptyList(),
                    remarks = remarks(navaid, matches.count { it == type } > 1),
                )
            }
    }

    private fun remarks(navaid: Navaid, duplicate: Boolean) = db.query(
        Nav2.TABLE_NAME, null, "${Nav2.NAVAID_ID} = ? AND ${Nav2.NAVAID_TYPE} = ?",
        arrayOf(navaid.ident, navaid.type), null, null, BaseColumns._ID,
    ).use { rows ->
        val owner = rows.getColumnIndex(Nav2.NAV1_ROW_ID)
        val lines = buildList {
            while (rows.moveToNext()) {
                if (owner >= 0 && rows.getLong(owner) != navaid.rowId) continue
                rows.text(Nav2.REMARK_TEXT).takeIf(String::isNotEmpty)?.let(::add)
            }
        }
        NavaidRemarks(lines, shared = owner < 0 && duplicate)
    }

    private fun outlets(ident: String): List<RadioOutlet> = db.query(
        Com.TABLE_NAME, null, "${Com.ASSOC_NAVAID_ID} = ?", arrayOf(ident), null, null, BaseColumns._ID,
    ).use { rows ->
        val outlets = linkedMapOf<String, MutableSet<String>>()
        while (rows.moveToNext()) {
            val fss = rows.text(Com.FSS_NAME).ifBlank { rows.text(Com.FSS_IDENT) }
            val type = rows.text(Com.COMM_OUTLET_TYPE)
            val label = listOf(fss, "Radio", type.takeIf(String::isNotEmpty)?.let { "($it)" })
                .filterNotNull().filter(String::isNotBlank).joinToString(" ")
            val channels = outletFrequencies(rows.text(Com.COMM_OUTLET_FREQS))
            if (channels.isNotEmpty()) outlets.getOrPut(label) { linkedSetOf() }.addAll(channels)
        }
        outlets.map { [name, channels] -> RadioOutlet(name, channels.toList()) }
    }
}

private fun Cursor.facts(navaid: Navaid): List<Pair<String, String>> = buildList {
    fun fact(label: String, value: String?) {
        if (!value.isNullOrBlank()) add(label to value)
    }
    fact("Class", text(Nav1.NAVAID_CLASS))
    fact("VOR service volume", serviceVolume(text(Nav1.PROTECTED_FREQUENCY_ALTITUDE)))
    if (getColumnIndex(Nav1.DME_SERVICE_VOLUME) >= 0) {
        fact("DME service volume", serviceVolume(text(Nav1.DME_SERVICE_VOLUME)))
    }
    fact("Operating hours", navaidHours(text(Nav1.OPERATING_HOURS)))
    if (navaid.frequency == null) fact("Paired frequency", pairedFrequency(navaid.channel))
    val variation = text(Nav1.MAGNETIC_VARIATION_DEGREES).toIntOrNull()
    if (variation != null && navaid.type !in setOf("DME", "VOT", "FAN MARKER")) {
        val direction = text(Nav1.MAGNETIC_VARIATION_DIRECTION)
        val year = text(Nav1.MAGNETIC_VARIATION_YEAR)
        fact("Magnetic variation", "$variation°$direction" + if (year.isBlank()) "" else " ($year)")
    }
    text(Nav1.POWER_OUTPUT).takeIf(String::isNotEmpty)?.let { fact("Power output", "$it W") }
    fact("Fan marker type", text(Nav1.FANMARKER_TYPE))
    fact("Voice feature", yesNo(text(Nav1.VOICE_FEATURE)))
    fact("Voice identification", yesNo(text(Nav1.AUTOMATIC_VOICE_IDENT)))
    val call = text(Nav1.RADIO_VOICE_CALL).takeUnless { it.equals("None", ignoreCase = true) }
    fact(if (navaid.type == "VOT") "Test signal" else "Radio call", call)
}
