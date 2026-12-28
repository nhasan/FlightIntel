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

import android.database.sqlite.SQLiteDatabase
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.afd.airportSummary
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Dtpp
import com.nadmm.airports.data.DatabaseManager.DtppCycle
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.forEach
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

internal const val LEGENDS = "frntmatter.pdf"

// Keep aliases used by older publications. The first code supplies the section title.
internal val procedureGroups = listOf(
    listOf("APD"), listOf("MIN"), listOf("STR", "STAR"), listOf("IAP"), listOf("DP"),
    listOf("DAU"), listOf("ODP", "DPO"), listOf("LAH"), listOf("HOT"),
)

internal enum class ProcedureValidity { UPCOMING, CURRENT, EXPIRED }

internal data class ProcedureCycle(val code: String, val starts: Instant, val expires: Instant) {
    fun validity(now: Instant) = when {
        now < starts -> ProcedureValidity.UPCOMING
        now >= expires -> ProcedureValidity.EXPIRED
        else -> ProcedureValidity.CURRENT
    }
}

private val cycleDate = DateTimeFormatter.ofPattern("HHmm'Z' MM/dd/uu", Locale.US)
    .withResolverStyle(ResolverStyle.STRICT)
private val spaces = Regex("\\s+")

/** The catalog gives the UTC date with variable spacing, e.g. 0901Z  12/24/26. */
internal fun procedureDate(text: String?): Instant? = try {
    text?.let { LocalDateTime.parse(it.trim().replace(spaces, " "), cycleDate).toInstant(ZoneOffset.UTC) }
} catch (_: DateTimeParseException) {
    null
}

/** Both FAA indexes use the same UTC timestamps, with independent edition identifiers and dates. */
internal fun chartCycle(identifier: String?, from: String?, to: String?): ProcedureCycle? {
    val code = identifier.orEmpty().trim()
    val start = procedureDate(from) ?: return null
    val end = procedureDate(to) ?: return null
    return if (!code.isFileName() || end <= start) null else ProcedureCycle(code, start, end)
}

internal fun SQLiteDatabase.procedureCycle(): ProcedureCycle? = query(
    DtppCycle.TABLE_NAME, arrayOf(DtppCycle.TPP_CYCLE, DtppCycle.FROM_DATE, DtppCycle.TO_DATE),
    null, null, null, null, null,
).use { cursor ->
    if (!cursor.moveToFirst()) return@use null
    chartCycle(cursor.getString(0), cursor.getString(1), cursor.getString(2))
}

internal data class ProcedureChart(
    val id: Long, val type: String, val name: String, val pdfName: String,
    val code: String = "", val action: String = "",
) {
    val deleted = action.startsWith("D")
    private val searchText = name.compact() + " " + code.compact()

    fun matches(term: String) = term in searchText
}

internal data class ProcedureGroup(
    val type: String, val title: String, val charts: List<ProcedureChart>,
) {
    private val categories = title.compact() + " " + when (type) {
        "STR" -> "STR STAR"
        "DP" -> "DP SID"
        "ODP" -> "ODP DPO"
        else -> type
    }

    fun matching(terms: List<String>): ProcedureGroup? {
        val remaining = terms.filterNot { it in categories }
        if (remaining.isEmpty()) return this
        val matches = charts.filter { chart -> remaining.all(chart::matches) }
        return if (matches.isEmpty()) null else copy(charts = matches)
    }
}

private fun String.compact() = uppercase().filter(Char::isLetterOrDigit)

internal fun List<ProcedureGroup>.findProcedures(query: String): List<ProcedureGroup> {
    val terms = query.split(spaces).map { it.compact() }.filter { it.isNotEmpty() }
    return if (terms.isEmpty()) this else mapNotNull { it.matching(terms) }
}

internal fun groupProcedures(charts: List<ProcedureChart>): List<ProcedureGroup> = buildList {
    for (types in procedureGroups) {
        val group = charts.filter { it.type in types }
        if (group.isNotEmpty()) add(ProcedureGroup(types.first(), DataUtils.decodeChartCode(types.first()), group))
    }
    if (isNotEmpty()) {
        add(ProcedureGroup("OTHER", "Other", listOf(ProcedureChart(-1, "OTHER", "Legends & General Information", LEGENDS))))
    }
}

internal fun List<ProcedureGroup>.publishedFiles() = flatMap { it.charts }
    .filterNot { it.deleted }.map { it.pdfName }.distinct()

internal data class ProcedureCatalog(
    val airport: AirportOverview, val cycle: ProcedureCycle, val volume: String, val groups: List<ProcedureGroup>,
) {
    // A diagram, minimums and other entries can share a page. Only file operations are deduplicated.
    val files = groups.publishedFiles()
}

internal sealed interface ProcedurePage {
    data object Loading : ProcedurePage
    data class Unavailable(val reason: String, val airport: AirportOverview? = null) : ProcedurePage
    data class Ready(val catalog: ProcedureCatalog) : ProcedurePage
}

internal fun DatabaseManager.procedures(site: String?): ProcedurePage {
    val fadds = getDatabase(DatabaseManager.DB_FADDS)
    val airport = site?.let {
        fadds?.query(Airports.TABLE_NAME, null, "${Airports.SITE_NUMBER} = ?", arrayOf(it), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.airportSummary() else null }
    } ?: return ProcedurePage.Unavailable("Airport data is unavailable.")
    val db = getDatabase(DatabaseManager.DB_DTPP)
        ?: return ProcedurePage.Unavailable("The instrument procedures database is unavailable.", airport)
    val cycle = db.procedureCycle()
        ?: return ProcedurePage.Unavailable("The chart cycle is missing or unreadable.", airport)

    // The heading can show ICAO, but the FAA code is the key in d-TPP. Preserve source order for ties.
    val charts = mutableListOf<ProcedureChart>()
    var volume = ""
    db.query(
        Dtpp.TABLE_NAME, arrayOf("_id", Dtpp.CHART_CODE, Dtpp.CHART_NAME, Dtpp.PDF_NAME, Dtpp.FAANFD18_CODE,
            Dtpp.USER_ACTION, Dtpp.TPP_VOLUME),
        "${Dtpp.FAA_CODE} = ?", arrayOf(airport.airport.faa), null, null, "CAST(${Dtpp.CHART_SEQ} AS INTEGER), _id",
    ).use { cursor ->
        cursor.forEach {
            if (volume.isEmpty()) volume = cursor.getString(6).orEmpty().trim()
            charts += ProcedureChart(
                cursor.getLong(0), cursor.getString(1).orEmpty(), cursor.getString(2).orEmpty(),
                cursor.getString(3).orEmpty(), cursor.getString(4).orEmpty(), cursor.getString(5).orEmpty(),
            )
        }
    }
    val groups = groupProcedures(charts)
    if (groups.isEmpty()) return ProcedurePage.Unavailable("No instrument procedures are listed for this airport.", airport)
    if (volume.isBlank() || charts.any { !it.deleted && it.pdfName.isBlank() }) {
        return ProcedurePage.Unavailable("The chart catalog is incomplete.", airport)
    }
    return ProcedurePage.Ready(ProcedureCatalog(airport, cycle, volume, groups))
}
