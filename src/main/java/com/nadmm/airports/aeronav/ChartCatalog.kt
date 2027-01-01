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

package com.nadmm.airports.aeronav

import android.database.sqlite.SQLiteException
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Dtpp
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.utils.forEach

private val regionNames = mapOf(
    "AK" to "Alaska", "EC" to "East Central", "NC" to "North Central", "NE" to "Northeast",
    "NW" to "Northwest", "PC" to "Pacific", "SC" to "South Central", "SE" to "Southeast", "SW" to "Southwest",
)

internal class ChartVolume(val code: String, val files: Set<String>) {
    val regionCode = code.substringBefore('-').ifBlank { code }
    val title = regionNames[regionCode]?.let { "$code · $it" } ?: code
    val total = files.size
}

internal class ChartRegion(val code: String, val volumes: List<ChartVolume>, val isHome: Boolean) {
    val name = regionNames[code] ?: code
}

internal class ChartCatalog(
    val cycle: ProcedureCycle, val volumes: List<ChartVolume>, val home: String?, val byAirport: Map<String, String>,
) {
    // Group in catalog order so the home volume leads its region and that region leads the list.
    val regions = volumes.groupBy { it.regionCode }.map { [code, group] ->
        ChartRegion(code, group, group.first().code == home)
    }

    fun volume(code: String) = volumes.firstOrNull { it.code == code }

    /** A Settings edit only changes the ordering. The index and the checked PDFs remain valid. */
    fun withHome(faa: String?): ChartCatalog {
        val code = faa?.let(byAirport::get)
        if (code == home) return this
        val ordered = volumes.sortedWith(compareBy<ChartVolume> { it.code != code }.thenBy { it.code })
        return ChartCatalog(cycle, ordered, code, byAirport)
    }
}

/** A published page can serve several airports. Count it once but retain each airport's lookup. */
internal class VolumeIndex {
    private val files = mutableMapOf<String, MutableSet<String>>()
    private val airports = mutableMapOf<String, String>()

    fun add(code: String, faa: String, name: String, action: String) {
        if (action.startsWith('D') || name.isSharedLegend() || !code.isFileName() || !name.isFileName()) return
        files.getOrPut(code) { linkedSetOf() } += name
        if (faa.isNotBlank()) airports.putIfAbsent(faa, code)
    }

    fun catalog(cycle: ProcedureCycle, homeFaa: String?): ChartCatalog? {
        if (files.isEmpty()) return null
        val volumes = files.keys.sorted().map { ChartVolume(it, files.getValue(it)) }
        return ChartCatalog(cycle, volumes, null, airports).withHome(homeFaa)
    }
}

internal fun DatabaseManager.chartCatalog(home: String): Pair<ChartCatalog, Long>? {
    val [db, revision] = catalogDatabase(DatabaseType.PROCEDURES) ?: return null
    val cycle = db.procedureCycle() ?: return null
    val index = VolumeIndex()
    db.query(
        Dtpp.TABLE_NAME, arrayOf(Dtpp.TPP_VOLUME, Dtpp.FAA_CODE, Dtpp.PDF_NAME, Dtpp.USER_ACTION),
        null, null, null, null, null,
    ).use { cursor ->
        cursor.forEach {
            index.add(
                cursor.getString(0).orEmpty().trim(), cursor.getString(1).orEmpty().trim(),
                cursor.getString(2).orEmpty(), cursor.getString(3).orEmpty(),
            )
        }
    }
    val catalog = index.catalog(cycle, homeFaa(home)) ?: return null
    return catalog to revision
}

// Settings can contain either code. An unavailable airport database must not prevent volume downloads.
internal fun DatabaseManager.homeFaa(home: String): String? {
    if (home.isBlank() || home == "TEST") return null
    return try {
        getDatabase(DatabaseManager.DB_FADDS)?.query(
            Airports.TABLE_NAME, arrayOf(Airports.FAA_CODE),
            "${Airports.ICAO_CODE} = ? OR ${Airports.FAA_CODE} = ?", arrayOf(home, home), null, null, null, "1",
        )?.use { if (it.moveToFirst()) it.getString(0) else null } ?: home
    } catch (_: SQLiteException) {
        home
    } catch (_: IllegalStateException) {
        home
    }
}
