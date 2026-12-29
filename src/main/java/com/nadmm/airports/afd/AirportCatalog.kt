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
import android.database.sqlite.SQLiteException
import com.nadmm.airports.aeronav.ProcedurePage
import com.nadmm.airports.aeronav.procedures
import com.nadmm.airports.afd.communications.communications
import com.nadmm.airports.afd.ils.IlsDetails
import com.nadmm.airports.afd.ils.ilsDetails
import com.nadmm.airports.afd.navaid.NavaidRepository
import com.nadmm.airports.afd.runway.RunwayDetails
import com.nadmm.airports.afd.runway.runwayDetails
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.data.DatabaseManager.States
import com.nadmm.airports.data.DatabaseUnavailableException

/** The two preferences that affect the offline airport query. */
internal data class AirportDetailsOptions(val home: String, val radius: Int)

/** Keep cursor ownership here, including when the initial read fails. */
internal inline fun <T> SQLiteDatabase.withAirport(site: String, read: (Cursor) -> T): T? {
    if (site.isBlank()) return null
    return rawQuery(
        "SELECT * FROM ${Airports.TABLE_NAME} a LEFT OUTER JOIN ${States.TABLE_NAME} s " +
            "ON a.${Airports.ASSOC_STATE} = s.${States.STATE_CODE} WHERE a.${Airports.SITE_NUMBER} = ?",
        arrayOf(site),
    ).use { if (it.moveToFirst()) read(it) else null }
}

/** Read on the IO dispatcher. A restored child can open before its parent has loaded. */
internal class AirportCatalog(private val manager: DatabaseManager, val site: String) {
    val revision get() = manager.airportRevision

    private fun database() = manager.getDatabase(DB_FADDS) ?: throw DatabaseUnavailableException(DB_FADDS)

    fun identity() = database().withAirport(site) { AirportRowReader(it).read() }

    fun notamTarget() = database().withAirport(site) { AirportRowReader(it).read().notamTarget(it.airportZone()) }

    fun overview() = database().withAirport(site) { it.airportSummary() }

    fun details(options: AirportDetailsOptions): AirportDetailsData? {
        if (site.isBlank()) return null
        val db = database()
        return db.withAirport(site) { row -> db.airportDetails(row, options.radius, options.home) }
    }

    fun procedures(overview: AirportOverview?): ProcedurePage {
        val airport = overview ?: try {
            manager.getDatabase(DB_FADDS)?.withAirport(site) { it.airportSummary() }
        } catch (_: SQLiteException) {
            null
        }
            ?: return ProcedurePage.Unavailable("Airport data is unavailable.")
        return try {
            manager.procedures(airport)
        } catch (_: SQLiteException) {
            ProcedurePage.Unavailable("Unable to read instrument procedures.", airport)
        }
    }

    fun communications() = database().run { withAirport(site) { communications(it) } }

    fun runway(id: String, field: AirportField?): RunwayDetails? {
        if (id.isBlank()) return null
        val db = database()
        val airport = field ?: db.withAirport(site) { db.airportField(it) } ?: return null
        return db.runwayDetails(airport, id)
    }

    fun ils(route: AirportRoute.Ils, overview: AirportOverview?): IlsDetails? {
        if (route.end.isBlank() || route.system.isBlank()) return null
        val db = database()
        val airport = overview ?: db.withAirport(site) { it.airportSummary() } ?: return null
        return db.ilsDetails(airport, route.end, route.system)
    }

    fun navaids(overview: AirportOverview?): NavaidRepository? {
        val db = database()
        val airport = overview ?: db.withAirport(site) { it.airportSummary() } ?: return null
        if (airport.airport.latitude == null || airport.airport.longitude == null) return null
        return NavaidRepository(db, airport)
    }
}
