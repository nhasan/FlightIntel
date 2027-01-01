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

import android.database.sqlite.SQLiteDatabase
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.searchTerm

/** The same ranked lookup backs compact suggestions and the full, filterable results. */
internal data class AirportSearch(val term: String, val submitted: Boolean) {
    val limit = if (submitted) null else "50"

    fun find(database: SQLiteDatabase): List<AirportListDataModel> {
        val text = term.searchTerm()?.uppercase() ?: return emptyList()
        // Reuse one bound, literal value. In particular, % and _ cannot become wildcards.
        val codePrefix = "instr(${Airports.ICAO_CODE}, ?1) = 1 OR instr(${Airports.FAA_CODE}, ?1) = 1"
        val selection = """
            $codePrefix OR instr(upper(${Airports.FACILITY_NAME}), ?1) > 0
                OR instr(upper(${Airports.ASSOC_CITY}), ?1) > 0
        """.trimIndent()
        val order = """
            CASE WHEN ${Airports.ICAO_CODE} = ?1 OR ${Airports.FAA_CODE} = ?1 THEN 0
                 WHEN $codePrefix THEN 1 ELSE 2 END,
            ${Airports.FACILITY_NAME} COLLATE NOCASE, ${Airports.FAA_CODE}, ${Airports.SITE_NUMBER}
        """.trimIndent()
        val rows = AirportsCursorHelper.query(database, selection, arrayOf(text), null, null, order, limit)
            .airportRows()
        return if (submitted) rows.withCardDetails(database) else rows
    }
}
