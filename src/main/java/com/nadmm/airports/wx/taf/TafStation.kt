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

package com.nadmm.airports.wx.taf

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.location.Location
import com.nadmm.airports.data.DatabaseManager.Wxs
import com.nadmm.airports.utils.DbUtils
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.GeoUtils

internal const val TAF_RADIUS_NM = 25

internal data class TafStation(
    val id: String, val name: String, val declination: Float, val position: String? = null,
)

/** The bearing is magnetic at the METAR station. The forecast winds use the issuer's declination. */
internal fun tafPosition(origin: String, distanceNm: Float, trueBearing: Float, originDeclination: Float): String {
    val distance = FormatUtils.formatNauticalMiles(distanceNm)
    if (distanceNm < 0.05f) return "$distance from $origin"
    val direction = GeoUtils.getCardinalDirection((trueBearing + originDeclination + 360f) % 360f)
    return "$distance $direction of $origin"
}

private val columns = arrayOf(
    Wxs.STATION_ID, Wxs.STATION_NAME, Wxs.STATION_SITE_TYPES,
    Wxs.STATION_LATITUDE_DEGREES, Wxs.STATION_LONGITUDE_DEGREES,
)

private fun Cursor.location() = Location("").apply {
    latitude = getDouble(getColumnIndexOrThrow(Wxs.STATION_LATITUDE_DEGREES))
    longitude = getDouble(getColumnIndexOrThrow(Wxs.STATION_LONGITUDE_DEGREES))
}

private fun Cursor.issuesTaf() = getString(getColumnIndexOrThrow(Wxs.STATION_SITE_TYPES)).orEmpty().contains("TAF")

private fun Cursor.station(location: Location, position: String? = null) = TafStation(
    getString(getColumnIndexOrThrow(Wxs.STATION_ID)), getString(getColumnIndexOrThrow(Wxs.STATION_NAME)).orEmpty(),
    GeoUtils.getMagneticDeclination(location), position,
)

/** Use the selected station as the origin even when the device is elsewhere. */
internal fun SQLiteDatabase.tafStation(id: String): TafStation? {
    val origin = query(Wxs.TABLE_NAME, columns, "${Wxs.STATION_ID}=?", arrayOf(id), null, null, null).use {
        if (!it.moveToFirst()) return null
        val location = it.location()
        if (it.issuesTaf()) return it.station(location)
        location
    }

    val declination = GeoUtils.getMagneticDeclination(origin)
    return DbUtils.getBoundingBoxCursor(
        this, Wxs.TABLE_NAME, columns, Wxs.STATION_LATITUDE_DEGREES, Wxs.STATION_LONGITUDE_DEGREES,
        origin, TAF_RADIUS_NM,
    ).use { cursor ->
        var nearest: TafStation? = null
        var nearestNm = Float.POSITIVE_INFINITY
        while (cursor.moveToNext()) {
            if (!cursor.issuesTaf()) continue
            val location = cursor.location()
            val distance = origin.distanceTo(location) / GeoUtils.METERS_PER_NAUTICAL_MILE
            if (distance <= TAF_RADIUS_NM && distance < nearestNm) {
                nearestNm = distance
                nearest = cursor.station(location, tafPosition(id, distance, origin.bearingTo(location), declination))
            }
        }
        nearest
    }
}
