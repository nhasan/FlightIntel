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

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.location.Location
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Awos1
import com.nadmm.airports.data.DatabaseManager.Awos2
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.data.DatabaseManager.Wxs
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.GeoUtils

/** Position is relative to the device or selected airport. Wind uses the station's declination. */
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
) {
    val subtitle = listOf(location, sensor).filter(String::isNotBlank).joinToString("\u00a0· ")
    val position = if (distance != null && bearing != null) {
        FormatUtils.formatDistanceAndCourse(distance, bearing)
    } else null
    val elevation: String?
        get() = elevationFeet?.let { FormatUtils.formatFeetMsl(it.toFloat()).replace(' ', '\u00a0') }
}

internal data class StationDetails(val station: WeatherStation, val remarks: List<String>)

/** As in Airport Details, use the full ICAO code. The FAA ID needn't be the last three letters. */
internal fun SQLiteDatabase.stationDetails(id: String): StationDetails? {
    val station = WxCursorHelper.query(
        this, "x.${Wxs.STATION_ID}=?", arrayOf(id), null, null,
        "w.${Awos1.COMMISSIONING_STATUS} DESC", "1", matchIcao = true,
    ).weatherStations(includeAlternate = true).firstOrNull() ?: return null
    val remarks = station.commissionedSensor?.let { sensor ->
        query(
            Awos2.TABLE_NAME, arrayOf(Awos2.WX_STATION_REMARKS),
            "${Awos2.WX_SENSOR_IDENT}=? AND ${Awos2.WX_SENSOR_TYPE}=?", arrayOf(sensor, station.sensor),
            null, null, null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) cursor.getString(0)?.trim()?.takeIf(String::isNotEmpty)?.let(::add)
            }
        }
    }
    return StationDetails(station, remarks.orEmpty())
}

internal fun SQLiteDatabase.favoriteWeatherStations(
    ids: Set<String>, origin: Location?,
): List<WeatherStation> = ids.chunked(900).flatMap { batch ->
    val selection = "x.${Wxs.STATION_ID} IN (${batch.joinToString { "?" }})"
    // A sensor can have both a retired and an active record under the same station ID.
    WxCursorHelper.query(this, selection, batch.toTypedArray(), null, null, "w.${Awos1.COMMISSIONING_STATUS} DESC", null)
        .weatherStations(origin)
}

/** NearbyWxCursor already includes the distance and course. Favorites can be anywhere. */
internal fun Cursor.weatherStations(origin: Location? = null, includeAlternate: Boolean = false): List<WeatherStation> = use { c ->
    val id = getColumnIndexOrThrow(Wxs.STATION_ID)
    val name = getColumnIndexOrThrow(Wxs.STATION_NAME)
    val type = getColumnIndexOrThrow(Awos1.WX_SENSOR_TYPE)
    val sensor = getColumnIndexOrThrow(Awos1.WX_SENSOR_IDENT)
    val status = getColumnIndex(Awos1.COMMISSIONING_STATUS)
    val city = getColumnIndexOrThrow(Airports.ASSOC_CITY)
    val state = getColumnIndexOrThrow(Airports.ASSOC_STATE)
    val frequency = getColumnIndexOrThrow(Awos1.STATION_FREQUENCY)
    val alternate = getColumnIndexOrThrow(Awos1.SECOND_STATION_FREQUENCY)
    val phone = getColumnIndexOrThrow(Awos1.STATION_PHONE_NUMBER)
    val elevation = getColumnIndexOrThrow(Wxs.STATION_ELEVATOIN_METER)
    val latitude = getColumnIndexOrThrow(Wxs.STATION_LATITUDE_DEGREES)
    val longitude = getColumnIndexOrThrow(Wxs.STATION_LONGITUDE_DEGREES)
    val distance = getColumnIndex(LocationColumns.DISTANCE)
    val bearing = getColumnIndex(LocationColumns.BEARING)
    val variation = origin?.let(GeoUtils::getMagneticDeclination)
    val measured = FloatArray(2)
    fun text(column: Int) = c.getString(column).orEmpty().trim()
    val seen = mutableSetOf<String>()

    buildList(c.count) {
        while (c.moveToNext()) {
            val stationId = text(id)
            if (stationId.isEmpty() || !seen.add(stationId)) continue
            val coordinates = if (c.isNull(latitude) || c.isNull(longitude)) null else Location("").also {
                it.latitude = c.getDouble(latitude)
                it.longitude = c.getDouble(longitude)
            }
            val nm: Float?
            val course: Float?
            if (origin != null && coordinates != null && variation != null) {
                Location.distanceBetween(
                    origin.latitude, origin.longitude, coordinates.latitude, coordinates.longitude, measured,
                )
                nm = measured[0] / GeoUtils.METERS_PER_NAUTICAL_MILE
                course = (measured[1] + variation + 360f) % 360f
            } else {
                nm = if (distance >= 0) c.getFloat(distance) else null
                course = if (bearing >= 0) c.getFloat(bearing) else null
            }
            val primary = text(frequency)
            val secondary = text(alternate)
            fun format(value: String) = value.toFloatOrNull()?.let(FormatUtils::formatFreq) ?: value
            val freq = if (includeAlternate && primary.isNotBlank() && secondary.isNotBlank()) {
                listOf(format(primary), format(secondary)).distinct().joinToString(" · ")
            } else format(primary.ifBlank { secondary })
            add(WeatherStation(
                id = stationId, name = text(name),
                location = listOf(text(city), text(state)).filter(String::isNotBlank).joinToString(", "),
                sensor = text(type).ifBlank { "ASOS/AWOS" },
                elevationFeet = text(elevation).toIntOrNull()?.let(DataUtils::metersToFeet),
                frequency = freq,
                phone = text(phone), declination = coordinates?.let(GeoUtils::getMagneticDeclination) ?: 0f,
                distance = nm, bearing = course,
                commissionedSensor = if (status >= 0 && text(status) == "Y") text(sensor) else null,
                latitude = coordinates?.latitude, longitude = coordinates?.longitude,
            ))
        }
    }
}
