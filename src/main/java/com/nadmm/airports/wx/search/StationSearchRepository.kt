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

package com.nadmm.airports.wx.search

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Awos1
import com.nadmm.airports.data.DatabaseManager.Wxs
import com.nadmm.airports.wx.utils.WxCursorHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Stations without a US sensor record are searchable, including Canadian stations. */
internal class StationSearchRepository(private val db: DatabaseManager) {
    private var index: Pair<SQLiteDatabase, StationSearch>? = null

    suspend fun load(): StationSearch? = withContext(Dispatchers.IO) { readCatalog() }

    // Search and Switch station can outlive each other. Rebuild when a new database takes effect.
    @Synchronized
    private fun readCatalog(): StationSearch? {
        return try {
            val database = db.getDatabase(DatabaseManager.DB_FADDS) ?: return null
            index?.let { [source, catalog] -> if (database === source) return catalog }
            val columns = arrayOf(
                Wxs.STATION_ID, Wxs.STATION_NAME, Wxs.STATION_STATE, Wxs.STATION_COUNTRY,
                "x.${Wxs.STATION_LATITUDE_DEGREES}", "x.${Wxs.STATION_LONGITUDE_DEGREES}",
                Airports.FAA_CODE, Airports.FACILITY_NAME, Airports.ASSOC_CITY, Airports.ASSOC_STATE,
                Awos1.WX_SENSOR_TYPE,
            )
            val stations = WxCursorHelper.query(
                database, "ifnull(w.${Awos1.COMMISSIONING_STATUS}, '') != 'N'",
                sortOrder = "w.${Awos1.COMMISSIONING_STATUS} DESC", columns = columns,
            ).use { cursor ->
                val id = cursor.getColumnIndexOrThrow(Wxs.STATION_ID)
                val name = cursor.getColumnIndexOrThrow(Wxs.STATION_NAME)
                val state = cursor.getColumnIndexOrThrow(Wxs.STATION_STATE)
                val country = cursor.getColumnIndexOrThrow(Wxs.STATION_COUNTRY)
                val latitude = cursor.getColumnIndexOrThrow(Wxs.STATION_LATITUDE_DEGREES)
                val longitude = cursor.getColumnIndexOrThrow(Wxs.STATION_LONGITUDE_DEGREES)
                val faa = cursor.getColumnIndexOrThrow(Airports.FAA_CODE)
                val airport = cursor.getColumnIndexOrThrow(Airports.FACILITY_NAME)
                val city = cursor.getColumnIndexOrThrow(Airports.ASSOC_CITY)
                val airportState = cursor.getColumnIndexOrThrow(Airports.ASSOC_STATE)
                val sensor = cursor.getColumnIndexOrThrow(Awos1.WX_SENSOR_TYPE)
                fun text(index: Int) = cursor.getString(index).orEmpty().trim()

                buildList(cursor.count) {
                    while (cursor.moveToNext()) {
                        val code = text(id)
                        if (code.isEmpty()) continue
                        val region = text(airportState).ifBlank { text(state) }
                        val location = listOf(text(city), region, if (text(country) == "CA") "Canada" else "")
                            .filter(String::isNotBlank).joinToString(", ")
                        add(SearchStation(
                            id = code, name = text(name), location = location, sensor = text(sensor),
                            latitude = text(latitude).toDoubleOrNull()?.takeIf { it in -90.0..90.0 },
                            longitude = text(longitude).toDoubleOrNull()?.takeIf { it in -180.0..180.0 },
                            faa = text(faa), airportName = text(airport),
                        ))
                    }
                }
            }
            StationSearch(stations).also { index = database to it }
        } catch (_: SQLiteException) {
            null
        }
    }
}
