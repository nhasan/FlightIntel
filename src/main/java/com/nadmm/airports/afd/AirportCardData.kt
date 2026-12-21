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

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.nadmm.airports.data.DatabaseManager.Runways
import com.nadmm.airports.data.DatabaseManager.Tower3
import com.nadmm.airports.utils.FormatUtils

internal data class AirportRunway(val id: String, val lengthFeet: Int) {
    val label: String
        get() = "Rwy\u00a0$id · " + FormatUtils.formatFeet(lengthFeet.toFloat()).replace(' ', '\u00a0')
}

internal data class AirportHelipad(val id: String, val lengthFeet: Int, val widthFeet: Int) {
    val area = lengthFeet.toLong() * widthFeet
    val label: String
        get() {
            val length = FormatUtils.formatNumber(lengthFeet.toFloat())
            val width = FormatUtils.formatNumber(widthFeet.toFloat())
            return "Helipad\u00a0$id · $length\u00a0×\u00a0$width\u00a0ft"
        }
}

internal fun largestHelipad(
    current: AirportHelipad?, publishedId: String, lengthFeet: Int, widthFeet: Int,
): AirportHelipad? {
    val id = publishedId.trim()
    if (!id.startsWith('H', ignoreCase = true) || lengthFeet <= 0 || widthFeet <= 0) return current
    val pad = AirportHelipad(id, lengthFeet, widthFeet)
    return if (current == null || pad.area > current.area || (pad.area == current.area && id < current.id)) {
        pad
    } else current
}

/** Match Airport Details' helipad rule and break ties by published ID, independent of row order. */
internal fun longestRunway(current: AirportRunway?, publishedId: String, lengthFeet: Int): AirportRunway? {
    val id = publishedId.trim()
    if (id.isEmpty() || id.startsWith('H', ignoreCase = true) || lengthFeet <= 0) return current
    if (current == null || lengthFeet > current.lengthFeet ||
        (lengthFeet == current.lengthFeet && id < current.id)
    ) return AirportRunway(id, lengthFeet)
    return current
}

/** Read both sets of one-to-many records off the UI thread without duplicating cards. */
internal fun List<AirportListDataModel>.withCardDetails(db: SQLiteDatabase): List<AirportListDataModel> {
    val airports = filter { it.operational }
    if (airports.isEmpty()) return this

    // ATIS may also be published at a non-towered airport.
    val frequencies = mutableMapOf<String, TowerFrequencies>()
    db.readCardRows(
        Tower3.TABLE_NAME,
        arrayOf(Tower3.FACILITY_ID, Tower3.MASTER_AIRPORT_FREQ_USE, Tower3.MASTER_AIRPORT_FREQ),
        airports.mapTo(mutableSetOf()) { it.faa },
    ) { cursor ->
        val radio = frequencies.getOrPut(cursor.getString(0)) { TowerFrequencies() }
        radio.add(cursor.getString(1).orEmpty(), cursor.getString(2).orEmpty())
    }

    val runways = mutableMapOf<String, AirportRunway?>()
    val helipads = mutableMapOf<String, AirportHelipad?>()
    db.readCardRows(
        Runways.TABLE_NAME,
        arrayOf(Runways.SITE_NUMBER, Runways.RUNWAY_ID, Runways.RUNWAY_LENGTH, Runways.RUNWAY_WIDTH),
        airports.mapTo(mutableSetOf()) { it.siteNumber },
    ) { cursor ->
        val site = cursor.getString(0)
        val id = cursor.getString(1).orEmpty()
        val length = cursor.getInt(2)
        runways[site] = longestRunway(runways[site], id, length)
        if (site.endsWith('H')) {
            helipads[site] = largestHelipad(helipads[site], id, length, cursor.getInt(3))
        }
    }

    return map { airport ->
        if (!airport.operational) return@map airport
        val channels = frequencies[airport.faa]?.channels()
        val runway = runways[airport.siteNumber]
        val helipad = helipads[airport.siteNumber]
        if (channels == null && runway == null && helipad == null) airport
        else airport.copy(channels = channels, longestRunway = runway, largestHelipad = helipad)
    }
}

/** The first column is the indexed airport key. Stay below SQLite's bound parameter limit. */
private inline fun SQLiteDatabase.readCardRows(
    table: String,
    columns: Array<String>,
    keys: Set<String>,
    read: (Cursor) -> Unit,
) {
    for (batch in keys.filter(String::isNotBlank).chunked(900)) {
        val selection = "${columns.first()} IN (${batch.joinToString { "?" }})"
        query(table, columns, selection, batch.toTypedArray(), null, null, null).use { cursor ->
            while (cursor.moveToNext()) read(cursor)
        }
    }
}
