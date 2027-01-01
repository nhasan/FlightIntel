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
import android.database.sqlite.SQLiteException
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.data.DatabaseManager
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

// The FAA retired the d-TPP copter field. The title can mark an approach or a departure, e.g. HUDSN ONE (COPTER).
private val helicopterMarker = Regex("""\b(?:HELI)?COPTER\b""", RegexOption.IGNORE_CASE)

internal data class ProcedureChart(
    val id: Long, val type: String, val name: String, val pdfName: String,
    val code: String = "", val action: String = "",
) {
    val deleted = action.startsWith("D")
    val helicopter = helicopterMarker.containsMatchIn(name)
    private val searchText = name.compact() + " " + code.compact()

    fun matchesHelicopter(term: String) = helicopter && "HELICOPTER".startsWith(term)

    fun matches(term: String) = term in searchText || matchesHelicopter(term)
}

internal data class ProcedureGroup(
    val type: String, val title: String, val charts: List<ProcedureChart>,
) {
    // Match whole groups only from a word boundary. "MIN" shouldn't return every Terminal Arrival.
    private val categories = buildList {
        for (i in title.indices) {
            if (i == 0 || title[i - 1].isWhitespace()) add(title.substring(i).compact())
        }
        add(type)
        when (type) {
            "STR" -> add("STAR")
            "DP" -> add("SID")
            "ODP" -> add("DPO")
        }
    }

    fun matchesCategory(term: String) = categories.any { it.startsWith(term) }

    fun matching(terms: List<String>): ProcedureGroup? {
        val remaining = terms.filterNot(::matchesCategory)
        if (remaining.isEmpty()) return this
        val matches = charts.filter { chart -> remaining.all(chart::matches) }
        return if (matches.isEmpty()) null else copy(charts = matches)
    }
}

private fun String.compact() = buildString {
    for (character in this@compact) if (character.isLetterOrDigit()) append(character.uppercaseChar())
}

internal fun procedureTerms(query: String) = query.split(spaces).map { it.compact() }.filter { it.isNotEmpty() }.distinct()

/** Map matches back to the published spelling, including punctuation inside a matching code. */
internal fun String.procedureMatches(terms: List<String>): List<IntRange> {
    if (terms.isEmpty()) return emptyList()
    val normalized = compact()
    val positions = indices.filter { this[it].isLetterOrDigit() }
    return buildList {
        for (term in terms) {
            if (term.isEmpty()) continue
            var start = normalized.indexOf(term)
            while (start >= 0) {
                add(positions[start]..positions[start + term.lastIndex])
                start = normalized.indexOf(term, start + term.length)
            }
        }
    }
}

internal fun List<ProcedureGroup>.findProcedures(terms: List<String>): List<ProcedureGroup> =
    if (terms.isEmpty()) this else mapNotNull { it.matching(terms) }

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

// d-TPP repeats the airport_name military attribute on each chart in the local index.
internal fun isMilitaryAirport(militaryUse: String?) = militaryUse?.trim().equals("M", ignoreCase = true)

internal data class ProcedureCatalog(
    val airport: AirportOverview, val cycle: ProcedureCycle, val volume: String, val groups: List<ProcedureGroup>,
    val militaryAirport: Boolean,
) {
    // A diagram, minimums and other entries can share a page. Only file operations are deduplicated.
    val files = groups.publishedFiles()
}

internal sealed interface ProcedurePage {
    val airport: AirportOverview?
    data class Loading(override val airport: AirportOverview? = null) : ProcedurePage
    data class Empty(override val airport: AirportOverview) : ProcedurePage
    data class Unavailable(val reason: String, override val airport: AirportOverview? = null) : ProcedurePage
    data class Ready(val catalog: ProcedureCatalog) : ProcedurePage {
        override val airport get() = catalog.airport
    }
}

internal enum class ProcedureAvailability { LISTED, NONE, MISSING, UNREADABLE }

/** A missing optional catalog must never hide Airport Details or imply that no charts are published. */
internal fun DatabaseManager.procedureAvailability(faa: String): ProcedureAvailability {
    return try {
        val db = getDatabase(DatabaseManager.DB_DTPP) ?: return ProcedureAvailability.MISSING
        if (db.procedureCycle() == null) return ProcedureAvailability.UNREADABLE
        val listed = db.query(
            Dtpp.TABLE_NAME, arrayOf(Dtpp.FAA_CODE), "${Dtpp.FAA_CODE} = ?", arrayOf(faa), null, null, null, "1",
        ).use { it.moveToFirst() }
        if (listed) ProcedureAvailability.LISTED else ProcedureAvailability.NONE
    } catch (_: SQLiteException) {
        ProcedureAvailability.UNREADABLE
    }
}

internal fun DatabaseManager.procedures(airport: AirportOverview): ProcedurePage {
    val db = getDatabase(DatabaseManager.DB_DTPP)
        ?: return ProcedurePage.Unavailable("The instrument procedures database is unavailable.", airport)
    val cycle = db.procedureCycle()
        ?: return ProcedurePage.Unavailable("The chart cycle is missing or unreadable.", airport)

    // The heading can show ICAO, but the FAA code is the key in d-TPP. Preserve source order for ties.
    val charts = mutableListOf<ProcedureChart>()
    var volume = ""
    var militaryAirport = false
    db.query(
        Dtpp.TABLE_NAME, arrayOf("_id", Dtpp.CHART_CODE, Dtpp.CHART_NAME, Dtpp.PDF_NAME, Dtpp.FAANFD18_CODE,
            Dtpp.USER_ACTION, Dtpp.TPP_VOLUME, Dtpp.MILITARY_USE),
        "${Dtpp.FAA_CODE} = ?", arrayOf(airport.airport.faa), null, null, "CAST(${Dtpp.CHART_SEQ} AS INTEGER), _id",
    ).use { cursor ->
        cursor.forEach {
            if (volume.isEmpty()) volume = cursor.getString(6).orEmpty().trim()
            if (cursor.isFirst) militaryAirport = isMilitaryAirport(cursor.getString(7))
            charts += ProcedureChart(
                cursor.getLong(0), cursor.getString(1).orEmpty(), cursor.getString(2).orEmpty(),
                cursor.getString(3).orEmpty(), cursor.getString(4).orEmpty(), cursor.getString(5).orEmpty(),
            )
        }
    }
    if (charts.isEmpty()) return ProcedurePage.Empty(airport)
    val groups = groupProcedures(charts)
    if (groups.isEmpty() || !volume.isFileName() || charts.any { !it.deleted && !it.pdfName.isFileName() }) {
        return ProcedurePage.Unavailable("The chart catalog is incomplete.", airport)
    }
    return ProcedurePage.Ready(ProcedureCatalog(airport, cycle, volume, groups, militaryAirport))
}
