/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.notams

import android.database.Cursor
import com.nadmm.airports.afd.withAirport
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import java.time.DateTimeException
import java.time.ZoneId

class AirportNotamActivity : NotamListActivity() {
    internal override fun resolveTarget(): NotamTarget? {
        val site = intent.getStringExtra(Airports.SITE_NUMBER) ?: return null
        return getDatabase(DB_FADDS).withAirport(site) { c ->
            val id = c.getString(c.getColumnIndexOrThrow(Airports.FAA_CODE))?.takeIf { it.isNotBlank() }
                ?: return@withAirport null
            val zone = c.getString(c.getColumnIndexOrThrow(Airports.TIMEZONE_ID))?.takeIf { it.isNotBlank() }?.let {
                try { ZoneId.of(it) } catch (_: DateTimeException) { null }
            }
            NotamTarget(
                id, c.getString(c.getColumnIndexOrThrow(Airports.FACILITY_NAME)),
                zone = zone, airport = position(c),
            )
        }
    }

    /** The airport's reference point, when the database gives one */
    private fun position(c: Cursor): NotamPosition? {
        val lat = c.getColumnIndex(Airports.REF_LATTITUDE_DEGREES)
        val lon = c.getColumnIndex(Airports.REF_LONGITUDE_DEGREES)
        if (lat < 0 || lon < 0 || c.isNull(lat) || c.isNull(lon)) return null
        return NotamPosition(c.getDouble(lat), c.getDouble(lon))
    }
}
