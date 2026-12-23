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
import com.nadmm.airports.data.DatabaseManager.Awos1
import com.nadmm.airports.data.DatabaseManager.Runways
import com.nadmm.airports.data.DatabaseManager.Tower2
import com.nadmm.airports.data.DatabaseManager.Tower3
import com.nadmm.airports.utils.FormatUtils

internal data class AirportRunway(val id: String, val lengthFeet: Int, val trueHeading: Int? = null) {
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
internal fun longestRunway(
    current: AirportRunway?, publishedId: String, lengthFeet: Int, heading: Int? = null, reciprocal: Int? = null,
): AirportRunway? {
    val id = publishedId.trim()
    if (id.isEmpty() || id.startsWith('H', ignoreCase = true) || lengthFeet <= 0) return current
    if (current == null || lengthFeet > current.lengthFeet ||
        (lengthFeet == current.lengthFeet && id < current.id)
    ) {
        // Use the published true axis on a north-up map. Either end gives the same orientation.
        val axis = heading?.takeIf { it in 1..360 } ?: reciprocal?.takeIf { it in 1..360 }
        return AirportRunway(id, lengthFeet, axis)
    }
    return current
}

internal data class AirportWeatherChannel(val sensor: String, val frequency: String)

/** The field's lights and right patterns can belong to a shorter runway. */
internal class AirportRunways {
    var runway: AirportRunway? = null
        private set
    var helipad: AirportHelipad? = null
        private set
    var hasEdgeLights = false
        private set
    val rightTraffic = sortedSetOf<String>()

    fun add(
        id: String, length: Int, width: Int, heading: Int, reciprocal: Int, edgeLights: String?,
        baseRight: String?, reciprocalRight: String?,
    ) {
        if (id.startsWith('H', ignoreCase = true)) {
            helipad = largestHelipad(helipad, id, length, width)
            return
        }
        if (id.isBlank() || length <= 0) return
        runway = longestRunway(runway, id, length, heading, reciprocal)
        when (edgeLights) {
            "LOW", "MED", "HIGH", "NSTD" -> hasEdgeLights = true
        }
        if (!baseRight.isNullOrBlank()) rightTraffic.add(baseRight)
        if (!reciprocalRight.isNullOrBlank()) rightTraffic.add(reciprocalRight)
    }
}

/** Read the one-to-many records off the UI thread without duplicating cards or querying on a map gesture. */
internal fun List<AirportListDataModel>.withCardDetails(
    db: SQLiteDatabase, includeMapData: Boolean = false,
): List<AirportListDataModel> {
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

    val sites = airports.mapTo(mutableSetOf()) { it.siteNumber }
    // Full search results also need tower hours to decide whether to show right traffic.
    val hours = mutableMapOf<String, String>()
    db.readCardRows(
        Tower2.TABLE_NAME, arrayOf(Tower2.FACILITY_ID, Tower2.CONTROL_TOWER_HOURS),
        airports.filter { it.tower == "Y" }.mapTo(mutableSetOf()) { it.faa },
    ) { cursor -> hours[cursor.getString(0)] = cursor.getString(1).orEmpty().trim() }

    val weather = mutableMapOf<String, AirportWeatherChannel>()
    if (includeMapData) {
        db.readCardRows(
            Awos1.TABLE_NAME,
            arrayOf(Awos1.SITE_NUMBER, Awos1.WX_SENSOR_TYPE, Awos1.COMMISSIONING_STATUS,
                Awos1.STATION_FREQUENCY, Awos1.SECOND_STATION_FREQUENCY),
            sites,
        ) { cursor ->
            if (cursor.getString(2) != "Y") return@readCardRows
            val site = cursor.getString(0)
            val sensor = cursor.getString(1).orEmpty().trim()
            val frequency = cursor.getString(3).orEmpty().trim().ifEmpty { cursor.getString(4).orEmpty().trim() }
            if (sensor.isNotBlank() && frequency.isNotBlank()) {
                val channel = AirportWeatherChannel(sensor, frequency)
                val previous = weather[site]
                weather[site] = if (previous == null || previous == channel) {
                    channel
                } else AirportWeatherChannel("WX", "Multiple")
            }
        }
    }

    val runways = mutableMapOf<String, AirportRunways>()
    db.readCardRows(
        Runways.TABLE_NAME,
        arrayOf(
            Runways.SITE_NUMBER, Runways.RUNWAY_ID, Runways.RUNWAY_LENGTH, Runways.RUNWAY_WIDTH,
            Runways.BASE_END_HEADING, Runways.RECIPROCAL_END_HEADING, Runways.EDGE_LIGHTS_INTENSITY,
            Runways.BASE_END_ID, Runways.BASE_END_RIGHT_TRAFFIC,
            Runways.RECIPROCAL_END_ID, Runways.RECIPROCAL_END_RIGHT_TRAFFIC,
        ),
        sites,
    ) { cursor ->
        val site = cursor.getString(0)
        fun rightEnd(index: Int) =
            if (cursor.getString(index + 1) == "Y") cursor.getString(index)?.trim() else null
        runways.getOrPut(site) { AirportRunways() }.add(
            cursor.getString(1).orEmpty().trim(), cursor.getInt(2), cursor.getInt(3),
            cursor.getInt(4), cursor.getInt(5), cursor.getString(6), rightEnd(7), rightEnd(9),
        )
    }

    return map { airport ->
        if (!airport.operational) return@map airport
        val channels = frequencies[airport.faa]?.channels()
        val field = runways[airport.siteNumber]
        airport.copy(
            channels = channels, longestRunway = field?.runway,
            largestHelipad = field?.helipad?.takeIf { airport.siteNumber.endsWith('H') },
            hasRunwayLights = field?.hasEdgeLights == true,
            rightTraffic = field?.rightTraffic?.toList().orEmpty(),
            towerHours = hours[airport.faa].orEmpty(), weatherChannel = weather[airport.siteNumber],
        )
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
