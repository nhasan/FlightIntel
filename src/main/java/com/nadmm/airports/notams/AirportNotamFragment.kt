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
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.data.DatabaseManager.Airports
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DateTimeException
import java.time.ZoneId

/** The NOTAMs at an airport; local times are in the airport's time zone */
class AirportNotamFragment : NotamFragmentBase() {
    private class Airport(val faaCode: String, val name: String?, val zone: ZoneId?, val position: NotamPosition?)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val siteNumber = arguments?.getString(Airports.SITE_NUMBER) ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val airport = withContext(Dispatchers.IO) {
                getAirportDetails(siteNumber)?.use { c ->
                    if (!c.moveToFirst()) return@use null
                    val zone = c.getString(c.getColumnIndexOrThrow(Airports.TIMEZONE_ID))
                        ?.takeIf { it.isNotBlank() }
                        ?.let { id -> try { ZoneId.of(id) } catch (_: DateTimeException) { null } }
                    Airport(
                        faaCode = c.getString(c.getColumnIndexOrThrow(Airports.FAA_CODE)),
                        name = c.getString(c.getColumnIndexOrThrow(Airports.FACILITY_NAME)),
                        zone = zone,
                        position = position(c),
                    )
                }
            } ?: return@launch
            showNotams(NotamTarget(airport.faaCode, airport.name), airport.zone, reference = airport.position)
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
